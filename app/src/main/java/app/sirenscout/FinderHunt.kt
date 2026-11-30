package app.sirenscout

/**
 * One hunt for a device with the live meter open: remembers the strongest reading so far, says
 * "warmer" each time the device is heard stronger than ever on this hunt, and notices when the
 * signal has dropped well below its best for a while - you probably walked past it.
 * (After RF Sentinel's Locate "warmer" and "you passed it".)
 */
class FinderHunt {
    var best: Int? = null
        private set
    var bestAt = 0L
        private set
    private var count = 0
    private var lastTime = 0L
    private val recent = ArrayDeque<Detections.Sample>()

    /** Feeds a reading; true when it is the strongest yet by a clear margin (a "warmer" moment). */
    fun add(s: Detections.Sample): Boolean {
        if (s.time <= lastTime) return false
        lastTime = s.time
        count++
        recent.addLast(s)
        while (recent.size > 1 && s.time - recent.first().time > RECENT_MS) recent.removeFirst()
        val b = best
        if (b == null || s.rssi > b) {
            best = s.rssi
            bestAt = s.time
            // The first few readings set the baseline; after that, a new best by 2 dB or more is news.
            return b != null && count > WARMUP && s.rssi - b >= WARMER_DB
        }
        return false
    }

    /**
     * Milliseconds since the strongest reading when the last few seconds have all been well below
     * it (you've probably gone past), else null.
     */
    fun passedFor(now: Long): Long? {
        val b = best ?: return null
        if (count < WARMUP || now - bestAt < PASSED_AFTER_MS) return null
        val window = recent.filter { now - it.time < PASSED_WINDOW_MS }
        if (window.size < 2) return null
        return if (window.all { it.rssi <= b - PASSED_DROP_DB }) now - bestAt else null
    }

    /** The newest reading, if it is fresh enough to beep on. */
    fun fresh(now: Long): Int? = recent.lastOrNull()?.takeIf { now - it.time < FRESH_MS }?.rssi

    companion object {
        const val WARMUP = 3
        const val WARMER_DB = 2
        const val PASSED_DROP_DB = 8
        const val PASSED_AFTER_MS = 5_000L
        const val PASSED_WINDOW_MS = 5_000L
        const val RECENT_MS = 15_000L
        /** No reading for this long: stay quiet rather than keep beeping on an old one. */
        const val FRESH_MS = 3_000L
    }
}
