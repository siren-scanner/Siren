package app.sirenscout

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** One direction a camera looks: compass bearing of the center and total width, in degrees. */
data class CameraView(val bearing: Float, val width: Float = DEFAULT_VIEW_WIDTH)

const val DEFAULT_VIEW_WIDTH = 50f

enum class CameraKind { PLATE_READER, SPEED, RED_LIGHT }

/**
 * A camera mapped in OpenStreetMap: plate readers (largely mapped by the DeFlock project), and
 * speed and red-light cameras.
 */
data class Camera(
    val id: Long,
    val lat: Double,
    val lon: Double,
    /** Where the camera points; empty when nobody mapped it. */
    val views: List<CameraView>,
    val maker: String?,
    val operator: String?,
    val kind: CameraKind = CameraKind.PLATE_READER,
    /** The speed limit it enforces, as mapped ("45 mph"), for speed cameras. */
    val maxspeed: String? = null,
) {
    val label get() = when (kind) {
        CameraKind.PLATE_READER -> maker?.let { "$it plate reader" } ?: "Plate reader"
        CameraKind.SPEED -> "Speed camera" + (maxspeed?.let { " · ${speedLimitText(it)}" } ?: "")
        CameraKind.RED_LIGHT -> "Red-light camera"
    }
    val source get() = if (kind == CameraKind.PLATE_READER) "OpenStreetMap / DeFlock" else "OpenStreetMap"
}

/** "45 mph" stays, a bare "50" (km/h in OpenStreetMap) becomes "50 km/h limit". */
fun speedLimitText(maxspeed: String): String {
    val v = maxspeed.trim()
    return if (v.toIntOrNull() != null) "$v km/h limit" else "$v limit"
}

/** Downloads and caches plate-reader locations around wherever the user is or is looking. */
object KnownCameras {
    private const val FETCH_RADIUS_M = 25_000
    /** An area counts as covered when we've fetched within this distance of it. */
    private const val COVERED_M = 15_000.0
    private const val MAX_AGE_MS = 7 * 24 * 3600_000L
    /** Public Overpass servers, tried in order. They're free and often busy, so be patient. */
    private val OVERPASS_URLS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
    )
    /**
     * After every server failed, wait before trying again - longer each time it keeps failing
     * (2, 5, 10, then 30 minutes), back to normal after a success.
     */
    internal val RETRY_DELAYS_MS = longArrayOf(2 * 60_000L, 5 * 60_000L, 10 * 60_000L, 30 * 60_000L)
    private var failures = 0

    private data class Area(val lat: Double, val lon: Double, val fetchedAt: Long)

    private val _cameras = MutableStateFlow<List<Camera>>(emptyList())
    val cameras: StateFlow<List<Camera>> = _cameras.asStateFlow()

    private var areas = listOf<Area>()
    private var loaded = false
    private var nextAttemptAt = 0L
    private val mutex = Mutex()

    // v2 added speed and red-light cameras: a new file so areas cached before get downloaded again.
    private fun file(context: Context) = File(context.filesDir, "known_cameras_v2.json")

    /** Fetches cameras around a point unless that area was fetched recently. Safe to call often. */
    suspend fun refreshAround(context: Context, lat: Double, lon: Double) = mutex.withLock {
        if (!loaded) load(context)
        val now = System.currentTimeMillis()
        val covered = CameraBulk.covers(context, lat, lon, now) || areas.any {
            now - it.fetchedAt < MAX_AGE_MS && Odometer.distanceM(it.lat, it.lon, lat, lon) < COVERED_M
        }
        if (covered || now < nextAttemptAt) return@withLock
        // The map-data servers only learn the area (rounded to 0.1°, about 10 km), not where you are.
        // Within 15 km of the rounded spot is still at least 10 km inside the 25 km downloaded.
        val qLat = roundForQuery(lat)
        val qLon = roundForQuery(lon)
        val fetched = OVERPASS_URLS.firstNotNullOfOrNull { url ->
            runCatching { fetch(url, qLat, qLon) }
                .onFailure { AppLog.w("Known camera download from $url failed", it) }
                .getOrNull()
        }
        if (fetched == null) {
            // From now, not from when this attempt started: three timeouts take minutes, so a wait
            // counted from the start had already passed and it retried straight away.
            nextAttemptAt = System.currentTimeMillis() + RETRY_DELAYS_MS[minOf(failures, RETRY_DELAYS_MS.size - 1)]
            failures++
            return@withLock
        }
        failures = 0
        nextAttemptAt = 0L
        val merged = (_cameras.value.associateBy { it.id } + fetched.associateBy { it.id }).values.toList()
        areas = areas.filter { now - it.fetchedAt < MAX_AGE_MS } + Area(qLat, qLon, now)
        _cameras.value = merged
        save(context)
        AppLog.i("Known cameras: ${fetched.size} downloaded, ${merged.size} cached")
    }

    internal fun roundForQuery(deg: Double) = Math.round(deg * 10) / 10.0

    private fun fetch(url: String, lat: Double, lon: Double): List<Camera> = fetchQuery(url, overpassQuery(lat, lon))

    private fun fetchQuery(url: String, query: String, readTimeoutMs: Int = 90_000): List<Camera> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            // Move on from a stuck server sooner (the query itself asks the server for at most 25 s).
            // The main server queues requests when busy; a small query took 38 s on a busy morning.
            conn.readTimeout = readTimeoutMs
            conn.doOutput = true
            // The servers' usage policy asks for an app name with a way to reach the project.
            conn.setRequestProperty("User-Agent", "Siren/${BuildConfig.VERSION_NAME} (Android; +${BuildConfig.REPO_URL})")
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write("data=${URLEncoder.encode(query, "UTF-8")}".toByteArray()) }
            if (conn.responseCode != 200) throw IllegalStateException("Overpass HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().readText())
            return parseOverpass(json)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Plate readers, speed cameras (highway=speed_camera) and the devices of speed and red-light
     * enforcement relations, around a point.
     */
    internal fun overpassQuery(lat: Double, lon: Double): String {
        val around = "(around:$FETCH_RADIUS_M,$lat,$lon)"
        return "[out:json][timeout:25];" +
            "(node[\"surveillance:type\"=\"ALPR\"]$around;node[\"highway\"=\"speed_camera\"]$around;)->.cams;" +
            "rel[\"type\"=\"enforcement\"][\"enforcement\"~\"^(maxspeed|average_speed|traffic_signals)$\"]$around->.rules;" +
            "node(r.rules:\"device\")->.devices;" +
            "(.cams;.devices;.rules;);out;"
    }

    /** Speed and red-light cameras only (plate readers come from DeFlock's files), for the pre-download. */
    internal fun speedQuery(lat: Double, lon: Double, radiusM: Int): String {
        val around = "(around:$radiusM,$lat,$lon)"
        return "[out:json][timeout:120];" +
            "node[\"highway\"=\"speed_camera\"]$around->.cams;" +
            "rel[\"type\"=\"enforcement\"][\"enforcement\"~\"^(maxspeed|average_speed|traffic_signals)$\"]$around->.rules;" +
            "node(r.rules:\"device\")->.devices;" +
            "(.cams;.devices;.rules;);out;"
    }

    /** Speed and red-light cameras within [radiusM] of a rounded point; null when every server failed. */
    internal fun fetchSpeedAround(lat: Double, lon: Double, radiusM: Int): List<Camera>? {
        val query = speedQuery(roundForQuery(lat), roundForQuery(lon), radiusM)
        return OVERPASS_URLS.firstNotNullOfOrNull { url ->
            runCatching { fetchQuery(url, query, readTimeoutMs = 150_000) }
                .onFailure { AppLog.w("Speed camera download from $url failed", it) }.getOrNull()
        }
    }

    /**
     * The pre-download's result: every camera of [kinds] within [radiusM] of the point is replaced by
     * [fresh] (so ones taken off the map disappear), others are kept. Saves the cache.
     */
    suspend fun replaceWithin(context: Context, lat: Double, lon: Double, radiusM: Double, kinds: Set<CameraKind>, fresh: List<Camera>) = mutex.withLock {
        if (!loaded) load(context)
        val kept = _cameras.value.filterNot { it.kind in kinds && Odometer.distanceM(lat, lon, it.lat, it.lon) <= radiusM }
        val merged = (kept.associateBy { it.id } + fresh.associateBy { it.id }).values.toList()
        _cameras.value = merged
        save(context)
        AppLog.i("Pre-downloaded cameras: ${fresh.size} (${merged.size} cached)")
    }

    /** Size of the camera cache on the phone. */
    fun cacheBytes(context: Context) = file(context).let { if (it.exists()) it.length() else 0L }

    fun parseOverpass(json: JSONObject): List<Camera> {
        val elements = json.optJSONArray("elements") ?: return emptyList()
        val all = List(elements.length()) { elements.getJSONObject(it) }
        // Enforcement relations say what their device nodes enforce, and sometimes the limit.
        val enforces = HashMap<Long, Pair<CameraKind, String?>>()
        for (r in all.filter { it.optString("type") == "relation" }) {
            val tags = r.optJSONObject("tags") ?: continue
            val kind = when (tags.optString("enforcement")) {
                "maxspeed", "average_speed" -> CameraKind.SPEED
                "traffic_signals" -> CameraKind.RED_LIGHT
                else -> continue
            }
            val limit = tags.optString("maxspeed").takeIf { it.isNotBlank() }
            val members = r.optJSONArray("members") ?: continue
            for (i in 0 until members.length()) {
                val m = members.getJSONObject(i)
                if (m.optString("type") == "node" && m.optString("role") == "device") {
                    // A red-light camera that also checks speed shows as a red-light camera.
                    val known = enforces[m.getLong("ref")]
                    if (known == null || kind == CameraKind.RED_LIGHT) enforces[m.getLong("ref")] = kind to (limit ?: known?.second)
                }
            }
        }
        return all.mapNotNull { e ->
            if (e.optString("type") != "node" || !e.has("lat")) return@mapNotNull null
            val tags = e.optJSONObject("tags") ?: JSONObject()
            fun tag(key: String) = tags.optString(key).takeIf { it.isNotBlank() }
            val id = e.getLong("id")
            val rule = enforces[id]
            val kind = when {
                tag("surveillance:type") == "ALPR" -> CameraKind.PLATE_READER
                rule != null -> rule.first
                tag("highway") == "speed_camera" -> CameraKind.SPEED
                else -> return@mapNotNull null
            }
            Camera(
                id = id,
                lat = e.getDouble("lat"),
                lon = e.getDouble("lon"),
                views = parseDirections(tag("camera:direction") ?: tag("direction")),
                maker = tag("manufacturer") ?: tag("brand"),
                operator = tag("operator"),
                kind = kind,
                maxspeed = if (kind == CameraKind.SPEED) tag("maxspeed") ?: rule?.second else null,
            )
        }
    }

    private fun load(context: Context) {
        loaded = true
        val f = file(context)
        if (!f.exists()) return
        runCatching {
            val json = JSONObject(f.readText())
            val a = json.getJSONArray("areas")
            areas = List(a.length()) { a.getJSONObject(it) }
                .map { Area(it.getDouble("lat"), it.getDouble("lon"), it.getLong("t")) }
            val c = json.getJSONArray("cameras")
            _cameras.value = List(c.length()) { c.getJSONObject(it) }.map {
                val views = it.getJSONArray("views")
                Camera(
                    id = it.getLong("id"),
                    lat = it.getDouble("lat"),
                    lon = it.getDouble("lon"),
                    views = List(views.length()) { i ->
                        views.getJSONArray(i).let { v -> CameraView(v.getDouble(0).toFloat(), v.getDouble(1).toFloat()) }
                    },
                    maker = it.optString("maker").takeIf { s -> s.isNotEmpty() },
                    operator = it.optString("operator").takeIf { s -> s.isNotEmpty() },
                    kind = runCatching { CameraKind.valueOf(it.optString("kind")) }.getOrDefault(CameraKind.PLATE_READER),
                    maxspeed = it.optString("maxspeed").takeIf { s -> s.isNotEmpty() },
                )
            }
        }
    }

    /** Called from inside the mutex. */
    private fun save(context: Context) {
        val json = JSONObject()
            .put("areas", JSONArray(areas.map { JSONObject().put("lat", it.lat).put("lon", it.lon).put("t", it.fetchedAt) }))
            .put("cameras", JSONArray(_cameras.value.map {
                JSONObject().put("id", it.id).put("lat", it.lat).put("lon", it.lon)
                    .put("views", JSONArray(it.views.map { v -> JSONArray().put(v.bearing.toDouble()).put(v.width.toDouble()) }))
                    .put("maker", it.maker ?: "").put("operator", it.operator ?: "")
                    .put("kind", it.kind.name).put("maxspeed", it.maxspeed ?: "")
            }))
        file(context).writeText(json.toString())
    }

    /** Ensures the cache is read so the map can show cameras before any fetch. */
    suspend fun ensureLoaded(context: Context) = mutex.withLock { if (!loaded) load(context) }
}

private val CARDINALS = listOf(
    "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
).withIndex().associate { (i, name) -> name to i * 22.5f }

/**
 * Parses OSM direction values: degrees ("270"), cardinals ("NE"), several separated by ";",
 * and ranges ("45-135", an explicit field of view).
 */
fun parseDirections(value: String?): List<CameraView> {
    if (value.isNullOrBlank()) return emptyList()
    return value.split(';').mapNotNull { part ->
        val p = part.trim().uppercase()
        (CARDINALS[p] ?: p.toFloatOrNull()?.let(::normalizeDegrees))?.let { return@mapNotNull CameraView(it) }
        val range = Regex("^(\\d+(?:\\.\\d+)?)\\s*-\\s*(\\d+(?:\\.\\d+)?)$").find(p) ?: return@mapNotNull null
        val a = range.groupValues[1].toFloat()
        var b = range.groupValues[2].toFloat()
        if (b < a) b += 360f // e.g. 315-45 wraps through north
        CameraView(normalizeDegrees((a + b) / 2), b - a)
    }
}

private fun normalizeDegrees(d: Float) = ((d % 360f) + 360f) % 360f

/** Smallest angle between two bearings, 0..180. */
fun angleBetween(a: Float, b: Float): Float {
    val d = abs(normalizeDegrees(a) - normalizeDegrees(b))
    return if (d > 180f) 360f - d else d
}

fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val p1 = Math.toRadians(lat1)
    val p2 = Math.toRadians(lat2)
    val dl = Math.toRadians(lon2 - lon1)
    val y = sin(dl) * cos(p2)
    val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
    return normalizeDegrees(Math.toDegrees(atan2(y, x)).toFloat())
}

enum class Facing(val text: String) {
    TOWARD("facing toward you - can read your front plate"),
    AWAY("facing the way you're going - reads your rear plate as you pass"),
    ACROSS("facing across your path"),
    UNKNOWN("direction not mapped"),
}

/** How a camera faces you, in words that fit its kind. */
fun facingText(camera: Camera, heading: Float?): String {
    val f = facing(camera, heading)
    if (camera.kind == CameraKind.PLATE_READER) return f.text
    return when (f) {
        Facing.TOWARD -> "facing toward you - checks traffic coming your way"
        Facing.AWAY -> "facing the way you're going - checks traffic from behind"
        Facing.ACROSS -> "facing across your path - may be for the cross street"
        Facing.UNKNOWN -> if (camera.kind == CameraKind.RED_LIGHT) "at the lights ahead" else "direction not mapped"
    }
}

/** Which cameras the user wants: plate readers always (when cameras are on), speed and red-light ones if chosen. */
fun List<Camera>.wanted(speedCameras: Boolean) = if (speedCameras) this else filter { it.kind == CameraKind.PLATE_READER }

/** Which way a camera faces relative to someone traveling on [heading]. */
fun facing(camera: Camera, heading: Float?): Facing {
    if (camera.views.isEmpty() || heading == null) return Facing.UNKNOWN
    if (camera.views.any { angleBetween(it.bearing, heading + 180f) <= 60f }) return Facing.TOWARD
    if (camera.views.any { angleBetween(it.bearing, heading) <= 60f }) return Facing.AWAY
    return Facing.ACROSS
}

/**
 * Cameras within [radiusM] that are ahead of you. With no reliable heading (standing still),
 * everything within range counts.
 */
fun camerasAhead(
    cameras: List<Camera>,
    lat: Double,
    lon: Double,
    heading: Float?,
    radiusM: Double,
): List<Pair<Camera, Double>> = cameras.mapNotNull { c ->
    val d = Odometer.distanceM(lat, lon, c.lat, c.lon)
    if (d > radiusM) return@mapNotNull null
    if (heading != null && d > 30 && angleBetween(bearingDeg(lat, lon, c.lat, c.lon), heading) > 60f) return@mapNotNull null
    c to d
}.sortedBy { it.second }

/** The point [meters] from here along [bearing] (degrees), on a sphere: (lat, lon). */
fun pointAhead(lat: Double, lon: Double, bearing: Float, meters: Double): Pair<Double, Double> {
    val r = 6_371_000.0
    val d = meters / r
    val b = Math.toRadians(bearing.toDouble())
    val p1 = Math.toRadians(lat)
    val l1 = Math.toRadians(lon)
    val p2 = Math.asin(sin(p1) * cos(d) + cos(p1) * sin(d) * cos(b))
    val l2 = l1 + atan2(sin(b) * sin(d) * cos(p1), cos(d) - sin(p1) * sin(p2))
    return Math.toDegrees(p2) to ((Math.toDegrees(l2) + 540) % 360 - 180)
}
