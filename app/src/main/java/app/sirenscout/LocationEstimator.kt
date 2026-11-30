package app.sirenscout

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** One signal reading taken at a known spot. */
data class Reading(val lat: Double, val lon: Double, val rssi: Double, val time: Long)

/** Where a stationary device probably is, and how sure we are (radius in metres: likely within, 8 in 10). */
data class LocationEstimate(val lat: Double, val lon: Double, val radiusM: Double, val readings: Int)

/**
 * Pinpoints a stationary transmitter from signal readings taken at many spots as you move past it
 * (RSSI multilateration). After RF Sentinel's Locator:
 *  - readings are grouped into spots about 4 m apart, each keeping its strongest reading (a fade
 *    only ever weakens a signal);
 *  - signal = P0 - 10·n·log10(d), with the power at 1 m (P0) kept within what real radios do, so a
 *    far device can't pass for a loud near one, and n (how fast it fades: ~2 in the open, 3.5
 *    among buildings) fitted for every candidate spot on a grid around the route;
 *  - the circle is where it is likely to be (8 in 10, from the fit's own noise), not a guess;
 *  - along one straight road, which side it's on can't be told: the centre goes on your route and
 *    the circle covers both sides, instead of a coin toss;
 *  - no estimate when the readings don't fit (it moved) or the circle would be as big as its reach.
 */
object LocationEstimator {
    const val MIN_READINGS = 8
    /** Spots closer than this are one. */
    private const val CELL_M = 4.0
    private const val MIN_SPOTS = 8
    /** The route must cover at least this much ground to say anything. */
    private const val MIN_SPREAD_M = 40.0
    /** Readings this flat carry no distance information. */
    private const val MIN_RSSI_RANGE_DB = 6.0
    /** Older readings are dropped: a parked car may leave. */
    private const val WINDOW_MS = 10 * 60_000L
    private const val SIGMA_DB = 6.0
    private const val MAX_RMS_DB = 10.0
    private const val GRID = 70
    private const val MAX_SPOTS = 120
    /** Spots spread less than this across the route's direction: one straight line. */
    private const val STRAIGHT_M = 6.0
    private const val GPS_ERROR_M = 5.0
    /** Chi-square (2 degrees of freedom) for 80 %. */
    private const val CHI2_80 = 3.22
    private const val METERS_PER_DEG_LAT = 110_540.0

    private class Radio(val p0Min: Double, val p0Max: Double, val reachM: Double)
    private val BLE = Radio(-85.0, -35.0, 150.0)
    private val WIFI = Radio(-60.0, -15.0, 250.0)
    private val EXPONENTS = doubleArrayOf(2.0, 2.5, 3.0, 3.5)

    fun estimate(readings: List<Reading>, wifi: Boolean = false): LocationEstimate? {
        if (readings.size < MIN_READINGS) return null
        val newest = readings.maxOf { it.time }
        val recent = readings.filter { newest - it.time <= WINDOW_MS }
        if (recent.size < MIN_READINGS) return null
        if (recent.maxOf { it.rssi } - recent.minOf { it.rssi } < MIN_RSSI_RANGE_DB) return null
        val radio = if (wifi) WIFI else BLE

        val lat0 = recent.map { it.lat }.average()
        val lon0 = recent.map { it.lon }.average()
        val mx = 111_320.0 * cos(Math.toRadians(lat0))

        // One spot per ~4 m cell: the average position there and its strongest reading.
        class Spot(var x: Double, var y: Double, var rssi: Double, var n: Int)
        val cells = HashMap<Long, Spot>()
        for (r in recent) {
            val x = (r.lon - lon0) * mx
            val y = (r.lat - lat0) * METERS_PER_DEG_LAT
            val key = ((x / CELL_M).roundToInt().toLong() shl 32) xor ((y / CELL_M).roundToInt().toLong() and 0xFFFFFFFFL)
            val s = cells[key]
            if (s == null) cells[key] = Spot(x, y, r.rssi, 1)
            else { s.x += (x - s.x) / (s.n + 1); s.y += (y - s.y) / (s.n + 1); s.n++; s.rssi = max(s.rssi, r.rssi) }
        }
        val spots = cells.values.sortedByDescending { it.rssi }.take(MAX_SPOTS)
        if (spots.size < MIN_SPOTS) return null
        var spread = 0.0
        for (i in spots.indices) for (j in i + 1 until spots.size) spread = max(spread, hypot(spots[i].x - spots[j].x, spots[i].y - spots[j].y))
        if (spread < MIN_SPREAD_M) return null

        val xs = DoubleArray(spots.size) { spots[it].x }
        val ys = DoubleArray(spots.size) { spots[it].y }
        val rs = DoubleArray(spots.size) { spots[it].rssi }
        val l10 = DoubleArray(spots.size)
        // Squared error at a candidate spot, with P0 (within the radio's range) and n fitted.
        fun sseAt(gx: Double, gy: Double): Double {
            for (k in xs.indices) { val dx = gx - xs[k]; val dy = gy - ys[k]; l10[k] = 5 * log10(max(dx * dx + dy * dy, 1.0)) }
            var best = Double.MAX_VALUE
            for (n in EXPONENTS) {
                var p0 = 0.0
                for (k in xs.indices) p0 += rs[k] + n * l10[k]
                p0 = (p0 / xs.size).coerceIn(radio.p0Min, radio.p0Max)
                var e = 0.0
                for (k in xs.indices) { val d = rs[k] + n * l10[k] - p0; e += d * d }
                if (e < best) best = e
            }
            return best
        }

        // Everywhere it could be heard from: the route's box plus the radio's reach.
        val minX = xs.min() - radio.reachM; val maxX = xs.max() + radio.reachM
        val minY = ys.min() - radio.reachM; val maxY = ys.max() + radio.reachM
        val step = max(maxX - minX, maxY - minY) / GRID
        val nx = ((maxX - minX) / step).toInt() + 1
        val ny = ((maxY - minY) / step).toInt() + 1
        val sse = DoubleArray(nx * ny)
        var best = 0
        for (iy in 0 until ny) for (ix in 0 until nx) {
            val i = iy * nx + ix
            sse[i] = sseAt(minX + ix * step, minY + iy * step)
            if (sse[i] < sse[best]) best = i
        }
        var bx = minX + (best % nx) * step; var by = minY + (best / nx) * step
        var bestSse = sse[best]
        val fine = step / 8
        val cx0 = bx; val cy0 = by
        for (j in -8..8) for (i in -8..8) {
            val e = sseAt(cx0 + i * fine, cy0 + j * fine)
            if (e < bestSse) { bestSse = e; bx = cx0 + i * fine; by = cy0 + j * fine }
        }
        if (sqrt(bestSse / spots.size) > MAX_RMS_DB) return null

        // 80 % region: every spot that fits nearly as well, with the noise never below what the fit shows.
        val sigma2 = max(SIGMA_DB * SIGMA_DB, bestSse / max(1, spots.size - 4))
        val region = sse.indices.filter { (sse[it] - bestSse) / sigma2 <= CHI2_80 }
        fun gx(i: Int) = minX + (i % nx) * step
        fun gy(i: Int) = minY + (i / nx) * step

        // One straight line can't tell the side: centre on the route, circle over both sides.
        var cx = bx; var cy = by
        val mX = xs.average(); val mY = ys.average()
        var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        for (k in xs.indices) { val dx = xs[k] - mX; val dy = ys[k] - mY; sxx += dx * dx; syy += dy * dy; sxy += dx * dy }
        sxx /= xs.size; syy /= xs.size; sxy /= xs.size
        val half = (sxx + syy) / 2
        val root = sqrt(((sxx - syy) / 2).let { it * it } + sxy * sxy)
        if (sqrt(max(0.0, half - root)) < STRAIGHT_M) {
            val ang = 0.5 * atan2(2 * sxy, sxx - syy)
            val ux = cos(ang); val uy = sin(ang)
            fun across(x: Double, y: Double) = (x - mX) * -uy + (y - mY) * ux
            val side = max(step, 2 * STRAIGHT_M)
            if (region.any { across(gx(it), gy(it)) > side } && region.any { across(gx(it), gy(it)) < -side }) {
                val along = (bx - mX) * ux + (by - mY) * uy
                cx = mX + along * ux; cy = mY + along * uy
            }
        }
        var reach = hypot(bx - cx, by - cy)
        for (i in region) reach = max(reach, hypot(gx(i) - cx, gy(i) - cy))
        val radius = hypot(reach + step / 2, GPS_ERROR_M)
        if (radius > radio.reachM) return null // no better than "somewhere within reach"

        return LocationEstimate(lat = lat0 + cy / METERS_PER_DEG_LAT, lon = lon0 + cx / mx, radiusM = radius, readings = recent.size)
    }

    /** A pin goes on the estimate only when it's this tight; otherwise the circle shows the area. */
    const val PIN_MAX_RADIUS_M = 35.0

    /** Typical spread of the readings, for tests and diagnostics. */
    fun rssiStdDev(readings: List<Reading>): Double {
        val m = readings.map { it.rssi }.average()
        return sqrt(readings.sumOf { (it.rssi - m) * (it.rssi - m) } / readings.size)
    }
}
