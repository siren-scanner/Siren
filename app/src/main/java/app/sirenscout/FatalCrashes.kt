package app.sirenscout

import android.content.Context
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * The optional US fatal-crash download: every fatal crash on US public roads in recent years, with
 * its location, from NHTSA's Fatality Analysis Reporting System (FARS, public domain). About 2.6 MB,
 * kept compressed on the phone and read into memory only while it's in use. Built by
 * tools/build-fatal-crashes.py.
 *
 * Places where people died in more than one crash close together show as crash spots on the map
 * and can warn you while driving ("Deadly stretch ahead"); single crashes show on the map only.
 */
object FatalCrashes {
    const val FILE_NAME = "fatal-crashes.txt.gz"
    private const val HEADER = "#siren-fatal-crashes 1"
    const val FEED_ID = "fars"
    /** Crashes this close together count as one place. */
    internal const val CLUSTER_M = 300.0
    /** Fatal crashes at one place before it warns. */
    const val ALERT_MIN = 2

    data class Crash(val lat: Double, val lon: Double, val year: Int, val month: Int, val hour: Int, val killed: Int, val road: String)

    /** The crashes, sorted by latitude, in parallel arrays (degrees x 100,000) to keep memory low. */
    internal class Data(val years: String, val lat: IntArray, val lon: IntArray, val meta: IntArray, val road: Array<String>)

    @Volatile private var data: Data? = null
    private val lock = Any()

    fun sources(): List<String> = buildList {
        for (base in listOf(DEFAULT_UPDATE_URL, FALLBACK_UPDATE_URL)) {
            if (base.isNotEmpty()) add(base.removeSuffix("/beta") + "/data/$FILE_NAME")
        }
        add("https://github.com/siren-scanner/Siren/releases/latest/download/$FILE_NAME")
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    fun installed(context: Context) = file(context).exists()
    fun sizeBytes(context: Context) = file(context).takeIf { it.exists() }?.length() ?: 0L

    /** "2020-2024", from the file's first line. */
    fun years(context: Context): String? = runCatching {
        GZIPInputStream(file(context).inputStream()).bufferedReader().use { it.readLine() }?.removePrefix(HEADER)?.trim()
    }.getOrNull()

    fun delete(context: Context) = synchronized(lock) {
        file(context).delete()
        data = null
        PoliceData.putExtra(FEED_ID, emptyList())
    }

    /** Downloads the file, replacing any older copy; [progress] gets bytes so far and the total (or -1). */
    fun download(context: Context, progress: (Long, Long) -> Unit) {
        var lastError: Exception? = null
        for (url in sources()) {
            try {
                install(context, url, progress)
                return
            } catch (e: Exception) {
                lastError = e
                AppLog.w("Fatal-crash download from $url failed: ${e.message}")
            }
        }
        throw lastError ?: IllegalStateException("No download address")
    }

    private fun install(context: Context, url: String, progress: (Long, Long) -> Unit) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        try {
            if (conn.responseCode != 200) throw IllegalStateException("Server said ${conn.responseCode}")
            val total = conn.contentLengthLong
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            var read = 0L
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n); read += n; progress(read, total)
                    }
                }
            }
            // Check it reads as a whole file before replacing the old one.
            val parsed = tmp.inputStream().use(::parse)
            if (parsed.lat.size < MIN_CRASHES) throw IllegalStateException("The file looks incomplete (${parsed.lat.size} crashes)")
            synchronized(lock) {
                if (!tmp.renameTo(file(context))) throw IllegalStateException("Couldn't save the file")
                data = parsed
            }
            AppLog.i("Fatal crashes installed: ${parsed.lat.size} crashes, ${parsed.years}")
        } finally {
            conn.disconnect()
        }
    }

    /** A real file has well over 100,000 crashes; far fewer means a broken download. */
    internal var MIN_CRASHES = 1000

    /** Reads a (gzipped) file into memory. */
    internal fun parse(gz: InputStream): Data {
        val lat = IntArrayBuilder(); val lon = IntArrayBuilder(); val meta = IntArrayBuilder()
        val roads = ArrayList<String>(); val pool = HashMap<String, String>()
        var years = ""
        GZIPInputStream(gz.buffered(), 64 * 1024).bufferedReader().use { input ->
            val first = input.readLine() ?: throw IllegalStateException("Empty file")
            if (!first.startsWith(HEADER)) throw IllegalStateException("Not a fatal-crash file")
            years = first.removePrefix(HEADER).trim()
            while (true) {
                val line = input.readLine() ?: break
                val p = line.split('\t')
                if (p.size < 6) continue
                val a = p[0].toDoubleOrNull() ?: continue
                val o = p[1].toDoubleOrNull() ?: continue
                val y = p[2].toIntOrNull() ?: continue
                lat.add(Math.round(a * 100_000).toInt())
                lon.add(Math.round(o * 100_000).toInt())
                // year since 1900 (8 bits) | month (4) | hour (7, 99 = unknown) | killed (8)
                meta.add(((y - 1900) shl 19) or ((p[3].toIntOrNull() ?: 0) shl 15) or ((p[4].toIntOrNull() ?: 99) shl 8) or ((p[5].toIntOrNull() ?: 1).coerceIn(0, 255)))
                val r = p.getOrElse(6) { "" }
                roads.add(pool.getOrPut(r) { r })
            }
        }
        return Data(years, lat.toArray(), lon.toArray(), meta.toArray(), roads.toTypedArray())
    }

    private class IntArrayBuilder {
        private var a = IntArray(1 shl 16); private var n = 0
        fun add(v: Int) { if (n == a.size) a = a.copyOf(a.size * 2); a[n++] = v }
        fun toArray() = a.copyOf(n)
    }

    private fun load(context: Context): Data? = data ?: synchronized(lock) {
        data ?: runCatching { file(context).takeIf { it.exists() }?.inputStream()?.use(::parse) }
            .onFailure { AppLog.w("Fatal crashes couldn't be read: ${it.message}") }.getOrNull()?.also { data = it }
    }

    /** Crashes within [radiusM] of a point. */
    fun near(context: Context, lat: Double, lon: Double, radiusM: Double): List<Crash> = load(context)?.let { near(it, lat, lon, radiusM) }.orEmpty()

    internal fun near(d: Data, lat: Double, lon: Double, radiusM: Double): List<Crash> {
        val dLat = radiusM / 111_000.0
        val lo = lowerBound(d.lat, Math.round((lat - dLat) * 100_000).toInt())
        val hiLat = Math.round((lat + dLat) * 100_000).toInt()
        val out = ArrayList<Crash>()
        var i = lo
        while (i < d.lat.size && d.lat[i] <= hiLat) {
            val a = d.lat[i] / 100_000.0; val o = d.lon[i] / 100_000.0
            if (Odometer.distanceM(lat, lon, a, o) <= radiusM) {
                val m = d.meta[i]
                out += Crash(a, o, (m ushr 19) + 1900, (m ushr 15) and 0xF, (m ushr 8) and 0x7F, m and 0xFF, d.road[i])
            }
            i++
        }
        return out
    }

    private fun lowerBound(a: IntArray, key: Int): Int {
        var lo = 0; var hi = a.size
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (a[mid] < key) lo = mid + 1 else hi = mid }
        return lo
    }

    /**
     * Groups [crashes] lying within [CLUSTER_M] of each other into places, as crash spots for the map
     * and the "ahead" warning: count = fatal crashes there, what = "fatal crashes on US-77".
     */
    fun places(crashes: List<Crash>, years: String): List<PoliceData.Hotspot> {
        val left = crashes.sortedBy { it.lat }.toMutableList()
        val out = ArrayList<PoliceData.Hotspot>()
        while (left.isNotEmpty()) {
            val seed = left.removeAt(0)
            val group = mutableListOf(seed)
            left.removeAll { c -> (Odometer.distanceM(seed.lat, seed.lon, c.lat, c.lon) <= CLUSTER_M).also { if (it) group += c } }
            val road = group.groupingBy { it.road }.eachCount().maxByOrNull { it.value }?.key?.takeIf { it.isNotBlank() }
            out += PoliceData.Hotspot(
                feedId = FEED_ID,
                lat = group.sumOf { it.lat } / group.size,
                lon = group.sumOf { it.lon } / group.size,
                count = group.size,
                peak = null,
                period = "in $years",
                what = (if (group.size == 1) "fatal crash" else "fatal crashes") + (road?.let { " on $it" } ?: ""),
                kind = "crashes",
            )
        }
        return out
    }

    /** Puts the crash places within [radiusM] of a point on the map (and in reach of the warning). */
    fun refreshAround(context: Context, lat: Double, lon: Double, radiusM: Double = 40_000.0) {
        val d = load(context) ?: return
        PoliceData.putExtra(FEED_ID, places(near(d, lat, lon, radiusM), d.years))
    }
}
