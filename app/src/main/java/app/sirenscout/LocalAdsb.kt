package app.sirenscout

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Aircraft heard by the phone's own radio dongle on 1090 MHz: pairs each aircraft's even / odd
 * position messages into a position, and keeps its callsign, altitude, speed and track. Works with no
 * internet; only aircraft within the antenna's reach. After RF Sentinel's AdsbTracker (GPL-3.0).
 */
object LocalAdsb {
    private class Plane(val icao: Int) {
        var lastSeen = 0L
        var callsign: String? = null
        var altitudeFt: Int? = null
        var speedKt: Double? = null
        var trackDeg: Double? = null
        var onGround = false
        var even: Cpr? = null
        var odd: Cpr? = null
        var lat = 0.0
        var lon = 0.0
        var positionAt = 0L
    }

    private class Cpr(val lat: Int, val lon: Int, val at: Long)

    private val planes = HashMap<Int, Plane>()
    @Volatile var messages = 0L
        private set
    /** When the dongle last listened on 1090 MHz (0: never this scan). */
    @Volatile var listenedAt = 0L

    @Synchronized fun clear() { planes.clear(); messages = 0; listenedAt = 0 }

    /** One message heard at [now]; [refLat] / [refLon]: where you are, when known. */
    @Synchronized fun add(f: ModeS.Frame, now: Long, refLat: Double?, refLon: Double?) {
        val info = ModeS.decode(f)
        val p = planes.getOrPut(info.icao) { Plane(info.icao) }
        messages++
        p.lastSeen = now
        info.callsign?.let { p.callsign = it.trim().ifEmpty { null } }
        info.altitudeFt?.let { p.altitudeFt = it }
        info.speedKt?.let { p.speedKt = it }
        info.trackDeg?.let { p.trackDeg = it }
        if (info.hasCpr) p.onGround = info.onGround
        val odd = info.cprOdd ?: return
        val cpr = Cpr(info.cprLat, info.cprLon, now)
        if (odd) p.odd = cpr else p.even = cpr
        val e = p.even
        val o = p.odd
        var pos: Pair<Double, Double>? = null
        if (e != null && o != null && kotlin.math.abs(e.at - o.at) <= PAIR_MS) pos = ModeS.globalPosition(e.lat, e.lon, o.lat, o.lon, oddNewer = odd)
        // One message alone decodes against the aircraft's own recent position, never against yours
        // (a far aircraft would land near you).
        if (pos == null && p.positionAt > 0 && now - p.positionAt <= PAIR_MS) pos = ModeS.localPosition(info.cprLat, info.cprLon, odd, p.lat, p.lon)
        if (pos == null || pos.first !in -90.0..90.0) return
        if (refLat != null && refLon != null && metersBetween(refLat, refLon, pos.first, pos.second) > MAX_RANGE_M) return
        p.lat = pos.first
        p.lon = pos.second
        p.positionAt = now
    }

    /** Aircraft with a recent position, in the same form as the online feed's. */
    @Synchronized fun located(now: Long): List<Adsb.Aircraft> = planes.values
        .filter { now - it.lastSeen <= STALE_MS && it.positionAt > 0 && now - it.positionAt <= STALE_MS }
        .map { Adsb.Aircraft("%06x".format(it.icao), it.callsign, it.lat, it.lon, it.altitudeFt, it.speedKt, it.trackDeg, it.onGround) }

    /** Aircraft heard recently without a position (Mode S replies, or ADS-B without GPS): address, altitude. */
    @Synchronized fun unlocated(now: Long): List<Pair<String, Int?>> = planes.values
        .filter { now - it.lastSeen <= STALE_MS && (it.positionAt == 0L || now - it.positionAt > STALE_MS) }
        .map { "%06x".format(it.icao) to it.altitudeFt }

    @Synchronized fun prune(now: Long) { planes.values.removeAll { now - it.lastSeen > STALE_MS } }

    private fun metersBetween(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val dLat = Math.toRadians(bLat - aLat)
        val dLon = Math.toRadians(bLon - aLon)
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * 6_371_000.0 * asin(sqrt(h))
    }

    private const val PAIR_MS = 10_000L
    /** Aircraft are only heard during the dongle's aircraft turn, so allow a few rounds' gap. */
    const val STALE_MS = 90_000L
    /** Farther than a 1090 MHz receiver in a car can hear: a bad decode. */
    private const val MAX_RANGE_M = 450_000.0
}
