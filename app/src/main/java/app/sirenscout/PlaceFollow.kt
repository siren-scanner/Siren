package app.sirenscout

/**
 * "Keeps turning up": a device heard at [MIN_PLACES] or more separate places along your way within
 * [WINDOW_MS] is following you, even with gaps between - FollowDetector only catches one that
 * stays in range most of the time. A place is where *you* were when it was heard, so a fixed
 * camera passed twice is one place. In memory only, forgotten after [WINDOW_MS].
 * (After RF Sentinel's PlaceFollow, itself after Chasing Your Tail.)
 */
class PlaceFollow {
    private class Visit(val at: Long, val lat: Double, val lon: Double)

    private val visits = HashMap<String, ArrayDeque<Visit>>()
    private val alerted = HashMap<String, Long>()

    /** [uid] was heard while you were at [lat], [lon]. */
    @Synchronized
    fun heard(uid: String, now: Long, lat: Double, lon: Double) {
        val list = visits.getOrPut(uid) { ArrayDeque() }
        if (list.lastOrNull()?.let { now - it.at < SAMPLE_MS } == true) return
        list.addLast(Visit(now, lat, lon))
        while (list.isNotEmpty() && now - list.first().at > WINDOW_MS) list.removeFirst()
        if (visits.size > MAX_DEVICES) {
            visits.entries.removeIf { now - (it.value.lastOrNull()?.at ?: 0L) > WINDOW_MS }
            if (visits.size > MAX_DEVICES) visits.entries.minWithOrNull(compareBy({ it.value.size }, { it.value.lastOrNull()?.at ?: 0L }))?.let { visits.remove(it.key) }
            alerted.entries.removeIf { now - it.value > WINDOW_MS }
        }
    }

    /** Separate places [uid] was heard at, if enough to call it following (spread over the follow time and distance), else 0. */
    @Synchronized
    fun places(uid: String, minDurationMs: Long, minDistanceM: Double): Int {
        val list = visits[uid] ?: return 0
        if (list.size < MIN_PLACES || list.last().at - list.first().at < minDurationMs) return 0
        val places = ArrayList<Visit>()
        for (v in list) if (places.none { metres(it, v) < PLACE_RADIUS_M }) places += v
        if (places.size < MIN_PLACES) return 0
        val spread = places.maxOf { a -> places.maxOf { b -> metres(a, b) } }
        return if (spread >= minDistanceM) places.size else 0
    }

    /** True once per [WINDOW_MS] per device when it qualifies: time to alert. */
    @Synchronized
    fun follower(uid: String, now: Long, minDurationMs: Long, minDistanceM: Double): Int {
        if (alerted[uid]?.let { now - it < WINDOW_MS } == true) return 0
        val n = places(uid, minDurationMs, minDistanceM)
        if (n > 0) alerted[uid] = now
        return n
    }

    /** It already alerted for staying in range: don't repeat it as "keeps turning up". */
    @Synchronized
    fun alertedNow(uid: String, now: Long) { alerted[uid] = now }

    private fun metres(a: Visit, b: Visit) = Odometer.distanceM(a.lat, a.lon, b.lat, b.lon)

    companion object {
        const val MIN_PLACES = 3
        const val PLACE_RADIUS_M = 300.0
        const val WINDOW_MS = 2 * 60 * 60_000L
        private const val SAMPLE_MS = 60_000L
        private const val MAX_DEVICES = 500
    }
}
