package app.sirenscout

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * What the radio receiver did this scan, for the check-up and the problem report. Counters only:
 * no places, no device IDs. Reset when scanning starts.
 */
object RadioStats {
    val sweeps = AtomicInteger()
    val savingSweeps = AtomicInteger()
    val connects = AtomicInteger()
    val dropouts = AtomicInteger()
    val bandHits = AtomicInteger()
    /** Band hits with a time-slot handset's rhythm. */
    val handsetHits = AtomicInteger()
    /** Sweeps where several channels jumped at once by a small amount: electrical noise, not radios. */
    val interferenceSweeps = AtomicInteger()
    /** Channels lit for minutes on end and learned as background (frequency in Hz -> times). */
    val steadyChannels = ConcurrentHashMap<Long, Int>()
    val tireBursts = AtomicInteger()
    val tireFrames = AtomicInteger()
    val tireSensors = AtomicInteger()
    /** Aircraft messages decoded by the dongle on 1090 MHz. */
    val aircraftMessages = AtomicInteger()
    /** Time actually spent listening on 315 MHz, the strongest burst over the noise, and the tire gain in use. */
    val tireListenMs = AtomicLong()
    @Volatile var tirePeakDb = 0.0
    @Volatile var tireGainTenths = 0
    /** How fast the dongle's data came in on the last full-speed sweep (expected ~2048 kB/s). */
    @Volatile var dataRateKbps = 0L
    /** Time connected to the dongle this scan. */
    val connectedMs = AtomicLong()
    @Volatile var connectedBeforeMs = 0L
    /** Time GPS said the phone was moving faster than walking. */
    val movingMs = AtomicLong()
    @Volatile var startedAt = 0L
    @Volatile var lastError: String? = null

    fun reset(now: Long = System.currentTimeMillis()) {
        listOf(sweeps, savingSweeps, connects, dropouts, bandHits, handsetHits, aircraftMessages, interferenceSweeps, tireBursts, tireFrames, tireSensors).forEach { it.set(0) }
        steadyChannels.clear()
        movingMs.set(0)
        tireListenMs.set(0); tirePeakDb = 0.0; tireGainTenths = 0; dataRateKbps = 0; connectedMs.set(0); connectedBeforeMs = 0
        startedAt = now
        lastError = null
    }

    fun snapshot(now: Long = System.currentTimeMillis()) = RadioCheck.Stats(
        minutes = if (startedAt == 0L) 0.0 else (now - startedAt) / 60_000.0,
        movingMinutes = movingMs.get() / 60_000.0,
        sweeps = sweeps.get(), savingSweeps = savingSweeps.get(), connects = connects.get(), dropouts = dropouts.get(),
        bandHits = bandHits.get(), interferenceSweeps = interferenceSweeps.get(), steadyChannels = steadyChannels.toMap(),
        tireBursts = tireBursts.get(), tireFrames = tireFrames.get(), tireSensors = tireSensors.get(), lastError = lastError,
    )
}

/**
 * Rules that sort what the radio did into "normal", "a setting worth changing" and "looks like a
 * bug - send a report". Rules decide; the on-device AI (where available) only puts the result in
 * plain words. Pure, for testing.
 */
object RadioCheck {
    data class Stats(
        val minutes: Double, val movingMinutes: Double,
        val sweeps: Int, val savingSweeps: Int, val connects: Int, val dropouts: Int,
        val bandHits: Int, val interferenceSweeps: Int, val steadyChannels: Map<Long, Int>,
        val tireBursts: Int, val tireFrames: Int, val tireSensors: Int, val lastError: String?,
    )

    data class Settings(val radioOn: Boolean, val bandsOn: Boolean, val tiresOn: Boolean, val thresholdDb: Float)

    enum class Level { OK, SUGGEST, BUG }
    enum class Fix { THRESHOLD_15, SETUP_GUIDE }

    data class Finding(val level: Level, val title: String, val detail: String, val fix: Fix? = null)

    const val RECOMMENDED_DB = 15f
    /** Errors meaning nothing answered on the dongle's port: it isn't plugged in or another app has it. */
    private val NOT_CONNECTED = listOf("ECONNREFUSED", "ConnectException", "SocketTimeoutException", "not connected")

    fun findings(s: Stats, set: Settings): List<Finding> = buildList {
        if (!set.radioOn) return@buildList
        // Siren couldn't reach the dongle at all: a setup problem (not plugged in, or another app has it), not a bug.
        val notConnected = s.sweeps == 0 && s.lastError?.let { e -> NOT_CONNECTED.any { e.contains(it) } } == true
        if (notConnected) {
            add(Finding(Level.SUGGEST, "Dongle not connected", "Siren couldn't reach the radio dongle. Plug it in firmly; close other radio apps " +
                "(like RF Sentinel), since only one app can use it; then unplug and replug it, and pick Siren if Android asks.", Fix.SETUP_GUIDE))
        } else if (s.sweeps == 0 && s.minutes >= 2) {
            add(Finding(Level.SUGGEST, "The radio never started", "No sweeps in %.0f minutes. Check the dongle is plugged in and Siren has USB permission.".format(s.minutes), Fix.SETUP_GUIDE))
        }
        if (s.dropouts >= 6) {
            add(Finding(Level.BUG, "The radio kept dropping out", "${s.dropouts} dropouts this scan. A loose cable or adapter can do this; if the cable is fine, send a report."))
        } else if (s.dropouts >= 3) {
            add(Finding(Level.SUGGEST, "The radio dropped out ${s.dropouts} times", "Check the USB cable and adapter are seated firmly."))
        }
        val steady = s.steadyChannels.size
        if (steady >= 3) {
            add(Finding(Level.BUG, "$steady radio channels stuck on", "Channels lit for minutes on end were ignored as interference. Several at once may be a Siren bug - send a report."))
        } else if (steady > 0) {
            add(Finding(Level.OK, "Ignored $steady always-on channel${if (steady == 1) "" else "s"}", "A channel lit for minutes on end is a fixed transmitter or interference, not a police radio, so it no longer alerts."))
        }
        if (s.sweeps >= 30 && s.interferenceSweeps * 10 >= s.sweeps) {
            add(Finding(Level.SUGGEST, "Lots of electrical noise", "In ${s.interferenceSweeps} of ${s.sweeps} sweeps many channels jumped at once. Move the dongle and antenna away from chargers, cables and the rear-window heater lines.", Fix.SETUP_GUIDE))
        }
        if (set.bandsOn && set.thresholdDb < RECOMMENDED_DB) {
            add(Finding(Level.SUGGEST, "Alert line is low (%.0f dB)".format(set.thresholdDb), "Below %.0f dB, ordinary noise can set off radio alerts. It doesn't change tire sensors.".format(RECOMMENDED_DB), Fix.THRESHOLD_15))
        }
        if (set.tiresOn && s.movingMinutes >= 10 && s.tireSensors == 0) {
            if (s.tireBursts >= 30 && s.tireFrames == 0) {
                add(Finding(Level.BUG, "Tire signals heard but none decoded", "${s.tireBursts} bursts on 315 MHz over %.0f minutes of driving, none readable. That points at Siren's decoder - send a report.".format(s.movingMinutes)))
            } else {
                add(Finding(Level.SUGGEST, "No tire sensors yet", "%.0f minutes of driving, no other car's sensors. They're weak: use the long antenna arms (22.6 cm / 8.9 in) or a wideband antenna, ideally outside the car.".format(s.movingMinutes), Fix.SETUP_GUIDE))
            }
        }
        if (s.lastError != null && s.sweeps == 0 && !notConnected) {
            add(Finding(Level.BUG, "Radio error", s.lastError))
        }
        if (isEmpty() && s.sweeps > 0) add(Finding(Level.OK, "Radio looks healthy", "${s.sweeps} sweeps, nothing unusual."))
    }

    /** True when Siren should suggest sending a problem report. */
    fun wantsReport(f: List<Finding>) = f.any { it.level == Level.BUG }

    /** Plain text, for the problem report and as the AI's input. */
    fun text(s: Stats, set: Settings): String = buildString {
        appendLine("Radio: ${if (set.radioOn) "on" else "off"}, bands ${if (set.bandsOn) "on" else "off"}, tires ${if (set.tiresOn) "on" else "off"}, alert line %.0f dB".format(set.thresholdDb))
        appendLine("Scan %.0f min, moving %.0f min; sweeps ${s.sweeps} (${s.savingSweeps} battery-saving); connects ${s.connects}, dropouts ${s.dropouts}".format(s.minutes, s.movingMinutes))
        appendLine("Band hits ${s.bandHits}; interference sweeps ${s.interferenceSweeps}; steady channels ${s.steadyChannels.entries.joinToString { "%.4f MHz x%d".format(it.key / 1e6, it.value) }.ifEmpty { "none" }}")
        appendLine("Tires: bursts ${s.tireBursts}, frames ${s.tireFrames}, sensors ${s.tireSensors}")
        appendLine("Aircraft from the dongle: ${RadioStats.aircraftMessages.get()} messages")
        appendLine("Detail: connected %.1f min, data %d kB/s (expect ~2048), 315 MHz listening %.0f s, tire gain %.1f dB, strongest burst %.0f dB".format(
            RadioStats.connectedMs.get() / 60_000.0, RadioStats.dataRateKbps, RadioStats.tireListenMs.get() / 1000.0,
            RadioStats.tireGainTenths / 10.0, RadioStats.tirePeakDb))
        s.lastError?.let { appendLine("Last radio error: $it") }
    }
}

/**
 * Closer / moving away, per band: a hit 6 dB stronger than the last one (within 2 minutes) is
 * getting closer, 6 dB weaker is moving away. A rough guide only (after RF Sentinel's trend calls).
 */
object RadioTrend {
    enum class Trend(val label: String, val sentence: String) {
        SAME("", ""),
        CLOSER(" · closer", "Stronger than a moment ago: getting closer"),
        AWAY(" · moving away", "Weaker than a moment ago: moving away"),
    }

    private const val STEP_DB = 6.0
    private const val WINDOW_MS = 120_000L
    private val last = HashMap<String, Pair<Long, Double>>()

    @Synchronized fun clear() = last.clear()

    @Synchronized fun update(key: String, aboveDb: Double, now: Long): Trend {
        val prev = last[key]
        last[key] = now to aboveDb
        if (prev == null || now - prev.first > WINDOW_MS) return Trend.SAME
        return when {
            aboveDb - prev.second >= STEP_DB -> Trend.CLOSER
            prev.second - aboveDb >= STEP_DB -> Trend.AWAY
            else -> Trend.SAME
        }
    }
}
