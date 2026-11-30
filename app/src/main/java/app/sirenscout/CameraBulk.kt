package app.sirenscout

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.cos

/**
 * Cameras downloaded ahead of time within a radius (10-200 km), kept offline and refreshed weekly
 * on Wi-Fi (after RF Sentinel's DeflockBulk / AlprStore):
 *  - plate readers from DeFlock's hourly snapshot of OpenStreetMap, served as 20-degree files on
 *    cdn.deflock.me: only whole files are asked for, so no position is sent; Siren keeps the ones
 *    within the radius;
 *  - speed and red-light cameras from OpenStreetMap's Overpass servers, which (like the everyday
 *    download) only learn the area rounded to about 10 km.
 * Data © OpenStreetMap contributors, ODbL.
 */
object CameraBulk {
    private const val INDEX_URL = "https://cdn.deflock.me/regions/index.json"
    const val REFRESH_MS = 7 * 24 * 3600_000L
    val RADIUS_KM = 10..200

    sealed interface State {
        data object Idle : State
        data class Working(val step: String, val fraction: Float) : State
        data class Done(val cameras: Int, val speedSkipped: Boolean) : State
        data class Failed(val reason: String) : State
    }

    val state = MutableStateFlow<State>(State.Idle)

    private fun sp(context: Context) = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)
    fun radiusKm(context: Context) = sp(context).getInt("bulk_radius_km", 100).coerceIn(RADIUS_KM.first, RADIUS_KM.last)
    fun setRadiusKm(context: Context, km: Int) = sp(context).edit().putInt("bulk_radius_km", km).apply()
    fun lastAt(context: Context) = sp(context).getLong("bulk_at", 0L)
    fun lastCount(context: Context) = sp(context).getInt("bulk_count", 0)
    private fun center(context: Context): Pair<Double, Double>? = sp(context).let {
        if (!it.contains("bulk_lat")) null else it.getFloat("bulk_lat", 0f).toDouble() to it.getFloat("bulk_lon", 0f).toDouble()
    }
    /** Forget the downloaded area (the cameras stay cached until the cache is cleared). */
    fun forget(context: Context) = sp(context).edit().remove("bulk_lat").remove("bulk_lon").remove("bulk_at").remove("bulk_count").apply()

    /** The pre-downloaded area covers this spot (with room to spare), so no everyday download is needed. */
    fun covers(context: Context, lat: Double, lon: Double, now: Long): Boolean {
        val c = center(context) ?: return false
        if (now - lastAt(context) > REFRESH_MS + 24 * 3600_000L) return false
        return Odometer.distanceM(c.first, c.second, lat, lon) < radiusKm(context) * 1000.0 - 25_000
    }

    // ---- pure parts (unit-tested) ----

    data class Index(val regions: List<String>, val tileUrl: String, val tileSizeDeg: Int)

    fun parseIndex(json: String): Index {
        val o = JSONObject(json)
        val r = o.getJSONArray("regions")
        return Index(List(r.length()) { r.getString(it) }, o.getString("tile_url"), o.getInt("tile_size_degrees"))
    }

    /** South, west, north, east of a circle of [radiusM] around a point. */
    fun box(lat: Double, lon: Double, radiusM: Double): DoubleArray {
        val dLat = radiusM / 110_540.0
        val dLon = radiusM / (111_320.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.01))
        return doubleArrayOf(lat - dLat, lon - dLon, lat + dLat, lon + dLon)
    }

    /** The files ("lat/lon" of their south-west corner) that overlap a box. */
    fun tilesFor(index: Index, box: DoubleArray): List<String> {
        val (s, w, n, e) = box.toList()
        val size = index.tileSizeDeg
        return index.regions.filter { key ->
            val (lat, lon) = key.split('/').map { it.toInt() }
            lat < n && lat + size > s && lon < e && lon + size > w
        }
    }

    fun tileUrl(index: Index, key: String) = index.tileUrl.replace("{lat}/{lon}", key)

    /**
     * Each object of a top-level JSON array, one at a time, so a file of 60,000 cameras never has
     * to be in memory at once.
     */
    fun eachObject(reader: Reader, onObject: (String) -> Unit) {
        val buf = StringBuilder()
        var depth = 0; var inString = false; var escaped = false
        val chunk = CharArray(16 * 1024)
        while (true) {
            val n = reader.read(chunk)
            if (n < 0) break
            for (i in 0 until n) {
                val ch = chunk[i]
                if (depth > 0) buf.append(ch)
                if (inString) {
                    if (escaped) escaped = false
                    else if (ch == '\\') escaped = true
                    else if (ch == '"') inString = false
                    continue
                }
                when (ch) {
                    '"' -> if (depth > 0) inString = true
                    '{' -> { if (depth == 0) { buf.setLength(0); buf.append(ch) }; depth++ }
                    '}' -> { depth--; if (depth == 0) { onObject(buf.toString()); buf.setLength(0) } }
                }
            }
        }
    }

    /** One DeFlock camera (id, lat, lon, tags) as a [Camera], through the usual OpenStreetMap parser. */
    fun parseCamera(obj: String): Camera? = runCatching {
        val o = JSONObject(obj).put("type", "node")
        if (o.optJSONObject("tags")?.has("surveillance:type") != true) o.put("tags", (o.optJSONObject("tags") ?: JSONObject()).put("surveillance:type", "ALPR"))
        KnownCameras.parseOverpass(JSONObject().put("elements", JSONArray().put(o))).firstOrNull()
    }.getOrNull()

    // ---- download ----

    private fun get(url: String, to: File): File {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("User-Agent", "Siren/${BuildConfig.VERSION_NAME} (Android; +${BuildConfig.REPO_URL})")
            if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
            conn.inputStream.use { input -> to.outputStream().use { input.copyTo(it) } }
            return to
        } finally {
            conn.disconnect()
        }
    }

    /** Downloads everything within [radiusKm] of a point (call off the main thread). */
    suspend fun download(context: Context, lat: Double, lon: Double, radiusKm: Int) {
        val app = context.applicationContext
        val radiusM = radiusKm * 1000.0
        try {
            state.value = State.Working("Finding DeFlock's files…", 0f)
            val index = parseIndex(get(INDEX_URL, File(app.cacheDir, "deflock-index.json")).readText())
            val tiles = tilesFor(index, box(lat, lon, radiusM))
            val plates = ArrayList<Camera>()
            tiles.forEachIndexed { i, key ->
                state.value = State.Working("Plate readers: file ${i + 1} of ${tiles.size}…", 0.1f + 0.6f * i / tiles.size.coerceAtLeast(1))
                val f = get(tileUrl(index, key), File(app.cacheDir, "deflock-tile.json"))
                f.bufferedReader().use { r ->
                    eachObject(r) { obj -> parseCamera(obj)?.takeIf { Odometer.distanceM(lat, lon, it.lat, it.lon) <= radiusM }?.let(plates::add) }
                }
                f.delete()
            }
            KnownCameras.replaceWithin(app, lat, lon, radiusM, setOf(CameraKind.PLATE_READER), plates)
            state.value = State.Working("Speed and red-light cameras…", 0.75f)
            val speed = KnownCameras.fetchSpeedAround(lat, lon, radiusM.toInt())
            if (speed != null) KnownCameras.replaceWithin(app, lat, lon, radiusM, setOf(CameraKind.SPEED, CameraKind.RED_LIGHT), speed)
            val count = plates.size + (speed?.size ?: 0)
            sp(app).edit().putFloat("bulk_lat", lat.toFloat()).putFloat("bulk_lon", lon.toFloat())
                .putLong("bulk_at", System.currentTimeMillis()).putInt("bulk_count", count).apply()
            state.value = State.Done(count, speedSkipped = speed == null)
        } catch (e: Exception) {
            AppLog.w("Camera pre-download failed", e)
            state.value = State.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** Weekly, on Wi-Fi (an unmetered network): download the same area again. */
    suspend fun maybeRefresh(context: Context) {
        val c = center(context) ?: return
        if (System.currentTimeMillis() - lastAt(context) < REFRESH_MS || state.value is State.Working) return
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        if (cm.activeNetwork == null || cm.isActiveNetworkMetered) return
        download(context, c.first, c.second, radiusKm(context))
    }
}
