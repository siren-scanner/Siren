package app.sirenscout

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

/**
 * Watches a list of frequencies through an rtl_tcp server (the "RTL2832U driver" Android app
 * with a USB RTL-SDR dongle, or rtl_tcp running on another machine) and reports when a channel
 * rises above its learned noise floor - i.e. someone is transmitting nearby.
 *
 * It only measures carrier power; it does not demodulate or decode anything.
 */
class RtlTcpMonitor(
    private val host: String,
    private val port: Int,
    private val freqsHz: List<Long>,
    private val gainTenthsDb: Int,
    private val thresholdDb: Float,
    private val onStatus: (String) -> Unit,
    private val onCarrier: (freqHz: Long, levelDb: Double, aboveFloorDb: Double) -> Unit,
    /** Radio bands to sweep for nearby transmitters, between rounds of [freqsHz]. */
    private val bands: List<RadioBand> = emptyList(),
    private val bandThresholdDb: Float = 15f,
    /** The alert line now (read every sweep, so changing the setting applies at once). */
    private val bandThresholdNow: () -> Float = { bandThresholdDb },
    /** A band hit, and whether it had a time-slot handset's rhythm (DMR / P25 Phase 2). */
    private val onBandHit: (RadioBand, ChannelFloors.Hit, Boolean) -> Unit = { _, _, _ -> },
    /** Ranges never to report ("462-469 business band" in Settings). */
    private val excludedHz: List<LongRange> = emptyList(),
    /** Listen for tire-pressure sensors on 315 MHz between sweeps. */
    private val tireSensors: Boolean = false,
    private val onTireReading: (TpmsDecode.Reading) -> Unit = {},
    /**
     * True to save battery (on battery and parked): rest between sweeps and skip tire sensors,
     * which parked cars around you rarely send anyway.
     */
    private val saving: () -> Boolean = { false },
    /** Listen for aircraft on 1090 MHz this round (read every round: the source can switch any time). */
    private val aircraft: () -> Boolean = { false },
    private val onAircraftFrame: (ModeS.Frame) -> Unit = {},
    /**
     * Before each connection attempt: (re)starts a local driver if needed and returns why it can't
     * run (shown as the status), else null. Lets a dongle that dropped out come back by itself.
     */
    private val beforeConnect: () -> String? = { null },
    /** A secret to send first (Siren's built-in driver), or null for a plain rtl_tcp server. */
    private val handshake: () -> ByteArray? = { null },
) {
    private val analyzer = BandAnalyzer(SAMPLE_RATE)
    /** Kept across reconnects, so a dropped connection doesn't restart learning. */
    private val bandFloors = bands.associate {
        it.id to ChannelFloors(bandThresholdDb) { ch -> RadioStats.steadyChannels.merge(ch, 1, Int::plus) }
    }
    /** Sweeps done, also kept across reconnects (a replugged dongle goes straight back to watching). */
    @Volatile private var sweepsDone = 0
    /** Set when the scan is stopping: the connection closing then isn't a dropout. */
    @Volatile var stopping = false
    /** Tire rounds in a row with no clipping, to step the gain back up. */
    private var cleanTireRounds = 0
    /** Index into [TIRE_GAINS]; kept across sweeps and reconnects. */
    @Volatile private var tireGain = TIRE_GAINS.lastIndex

    suspend fun run() = withContext(Dispatchers.IO) {
        if (freqsHz.isEmpty() && bands.isEmpty() && !tireSensors) {
            onStatus("no frequencies or bands configured")
            return@withContext
        }
        val floors = DoubleArray(freqsHz.size) { Double.NaN }
        var sweeps = 0
        while (isActive) {
            try {
                val why = beforeConnect()
                if (why != null) {
                    onStatus(why)
                    delay(3000)
                } else Socket().use { socket ->
                    onStatus("connecting to $host:$port…")
                    socket.connect(InetSocketAddress(host, port), 3000)
                    handshake()?.let { socket.getOutputStream().apply { write(it); flush() } }
                    socket.soTimeout = 5000
                    RadioStats.connects.incrementAndGet()
                    val since = System.currentTimeMillis()
                    val before = sweepsDone
                    RadioDiary.add("radio connected")
                    try { sweeps = session(socket, floors, sweeps) }
                    catch (e: IOException) {
                        // Siren stopping closes the connection on purpose: not a dropout.
                        if (stopping) throw CancellationException("scan stopped")
                        // One dropout per lost connection (failed reconnects after it aren't more dropouts).
                        RadioStats.dropouts.incrementAndGet()
                        RadioDiary.add("radio connection lost after %.1f min, %d sweeps (%s)".format(
                            (System.currentTimeMillis() - since) / 60_000.0, sweepsDone - before, e.javaClass.simpleName + (e.message?.let { ": " + it.take(80) } ?: "")))
                        throw e
                    }
                    finally { RadioStats.connectedBeforeMs = RadioStats.connectedMs.get() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                RadioStats.lastError = e.javaClass.simpleName + (e.message?.let { ": " + it.take(120) } ?: "")
                onStatus(
                    if (e is java.net.ConnectException || e.message?.contains("ECONNREFUSED") == true || e is java.net.SocketTimeoutException)
                        (if (host == "127.0.0.1" || host == "localhost") "dongle not connected - retrying" else "can't reach the radio at $host:$port - retrying")
                    else "radio connection lost - retrying",
                )
                delay(3000)
            }
        }
    }

    private suspend fun session(socket: Socket, floors: DoubleArray, startSweeps: Int): Int {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream(), 1 shl 16))
        val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

        val header = ByteArray(12)
        input.readFully(header)
        if (String(header, 0, 4, Charsets.US_ASCII) != "RTL0") throw IOException("not an rtl_tcp server")

        fun command(cmd: Int, value: Int) {
            out.writeByte(cmd)
            out.writeInt(value)
            out.flush()
        }
        command(CMD_SAMPLE_RATE, SAMPLE_RATE)
        command(CMD_GAIN_MODE, 1) // manual gain, so levels are comparable over time
        command(CMD_GAIN, gainTenthsDb)
        command(CMD_AGC, 0)

        val settle = ByteArray(SETTLE_BYTES)
        val measure = ByteArray(MEASURE_BYTES)
        var sweeps = maxOf(startSweeps, sweepsDone)
        val sessionStart = System.currentTimeMillis()
        while (currentCoroutineContext().isActive) {
            val sweepStart = System.currentTimeMillis()
            var sweepBytes = 0L
            var busiest = ""
            var busiestAbove = Double.NEGATIVE_INFINITY
            for (i in freqsHz.indices) {
                // Tune below the target so the dongle's DC spike stays out of the channel.
                command(CMD_FREQ, (freqsHz[i] - IF_OFFSET_HZ).toInt())
                input.readFully(settle) // samples still in flight from the previous frequency
                input.readFully(measure)
                val level = channelPowerDb(measure)

                val floor = floors[i]
                floors[i] = when {
                    floor.isNaN() -> level
                    level < floor -> floor + (level - floor) * 0.5 // drop quickly to the quietest level
                    else -> floor + (level - floor) * 0.02 // creep up slowly, so always-on carriers fade out
                }
                val above = level - floor
                if (sweeps >= WARMUP_SWEEPS && above >= thresholdDb) onCarrier(freqsHz[i], level, above)
                if (above > busiestAbove) {
                    busiestAbove = above
                    busiest = "%.4f".format(Locale.US, freqsHz[i] / 1e6)
                }
            }
            // Band watch: step across each band, looking for a channel that suddenly lights up.
            val hits = ArrayList<Triple<RadioBand, ChannelFloors.Hit, Boolean>>()
            val line = bandThresholdNow()
            bandFloors.values.forEach { it.thresholdDb = line }
            for (band in bands) {
                val floors = bandFloors.getValue(band.id)
                for (center in analyzer.steps(band)) {
                    command(CMD_FREQ, center.toInt())
                    input.readFully(settle)
                    input.readFully(measure)
                    sweepBytes += SETTLE_BYTES + MEASURE_BYTES
                    floors.update(analyzer.channelPowers(measure, center, band))
                        ?.takeIf { h -> excludedHz.none { h.channelHz in it } }
                        ?.let { h ->
                            // Same capture, in 2 ms steps: a handset's on/off time-slot rhythm?
                            val handset = !band.cellular && run {
                                val floor = h.levelDb - h.aboveDb
                                val levels = analyzer.channelLevelsOverTime(measure, center, h.channelHz, band.channelHz)
                                SlotRhythm.isHandset(FloatArray(levels.size) { (levels[it] - floor).toFloat() })
                            }
                            hits += Triple(band, h, handset)
                        }
                }
            }
            // Cellular signals are wide by nature, so they never count towards the interference rule.
            val (cell, narrow) = hits.partition { it.first.cellular }
            val noise = isInterference(narrow.map { it.second }, line)
            if (noise) RadioStats.interferenceSweeps.incrementAndGet()
            (if (noise) cell else hits).forEach { (band, hit, handset) ->
                RadioStats.bandHits.incrementAndGet()
                if (handset) RadioStats.handsetHits.incrementAndGet()
                onBandHit(band, hit, handset)
            }
            val save = saving()
            // Tire sensors send a short burst about once a minute while driving: listen a few seconds each round.
            if (tireSensors && !save) {
                // Tuned a multiple of the decoder's rate below 315 MHz, so the dongle's centre spike
                // falls on a null (see TpmsDecode.Demod). Exact decoders per sensor make, with checksums.
                command(CMD_FREQ, (TPMS_HZ - TpmsDecode.RATE).toInt())
                // Other cars' sensors are faint (milliwatts, behind a wheel): the tuner's top gain while
                // listening for them, stepped down when samples clip, then back for the bands (after RF Sentinel).
                command(CMD_GAIN, TIRE_GAINS[tireGain])
                input.readFully(settle)
                val demod = TpmsDecode.Demod(SAMPLE_RATE, TpmsDecode.RATE.toDouble(), onTireReading)
                val chunk = ByteArray(TIRE_CHUNK_BYTES)
                val listenStart = System.currentTimeMillis()
                var clipped = 0L
                repeat(TIRE_LISTEN_CHUNKS) {
                    input.readFully(chunk)
                    for (b in chunk) { val v = b.toInt() and 0xFF; if (v == 0 || v == 255) clipped++ }
                    demod.feed(chunk, chunk.size / 2)
                }
                sweepBytes += SETTLE_BYTES + TIRE_CHUNK_BYTES.toLong() * TIRE_LISTEN_CHUNKS
                // More than 1 sample in 200 at the rails: too much gain for what's around, step down.
                if (clipped * 200 > TIRE_CHUNK_BYTES.toLong() * TIRE_LISTEN_CHUNKS) {
                    if (tireGain > 0) tireGain--
                    cleanTireRounds = 0
                } else if (clipped == 0L && tireGain < TIRE_GAINS.lastIndex && ++cleanTireRounds >= GAIN_UP_ROUNDS) {
                    // Whatever was loud (a key fob, a nearby transmitter) has gone: back up a step.
                    tireGain++
                    cleanTireRounds = 0
                }
                command(CMD_GAIN, gainTenthsDb)
                RadioStats.tireListenMs.addAndGet(System.currentTimeMillis() - listenStart)
                RadioStats.tireGainTenths = TIRE_GAINS[tireGain]
                if (demod.peakDb > RadioStats.tirePeakDb) RadioStats.tirePeakDb = demod.peakDb
            }
            // Aircraft (ADS-B / Mode S) on 1090 MHz: needs 2.4 MS/s and full gain, then back to the bands' settings.
            if (aircraft()) {
                command(CMD_SAMPLE_RATE, ModeS.SAMPLE_RATE)
                command(CMD_FREQ, ModeS.FREQ_HZ.toInt())
                command(CMD_GAIN, TIRE_GAINS.last())
                input.readFully(ByteArray(ADSB_SETTLE_BYTES))
                val buf = ByteArray(ADSB_XFER)
                val mag = IntArray(ADSB_XFER / 2 + ModeS.OVERLAP)
                val frames = ArrayList<ModeS.Frame>()
                val demod = ModeS.Demod()
                var have = 0
                repeat(ADSB_CHUNKS) {
                    input.readFully(buf)
                    ModeS.magnitudes(buf, ADSB_XFER / 2, mag, have)
                    val total = have + ADSB_XFER / 2
                    demod.scan(mag, total, frames)
                    System.arraycopy(mag, total - ModeS.OVERLAP, mag, 0, ModeS.OVERLAP)
                    have = ModeS.OVERLAP
                }
                frames.forEach(onAircraftFrame)
                LocalAdsb.listenedAt = System.currentTimeMillis()
                RadioStats.aircraftMessages.addAndGet(frames.size)
                sweepBytes += ADSB_SETTLE_BYTES + ADSB_XFER.toLong() * ADSB_CHUNKS + SETTLE_BYTES
                command(CMD_SAMPLE_RATE, SAMPLE_RATE)
                command(CMD_GAIN, gainTenthsDb)
                input.readFully(settle)
            }
            sweeps++
            sweepsDone = sweeps
            val took = System.currentTimeMillis() - sweepStart
            if (!save && took > 0) RadioStats.dataRateKbps = sweepBytes / took // bytes per ms = kB/s
            RadioStats.connectedMs.set(RadioStats.connectedBeforeMs + System.currentTimeMillis() - sessionStart)
            RadioStats.sweeps.incrementAndGet()
            if (save) RadioStats.savingSweeps.incrementAndGet()
            if (save) {
                // Rest, then drop whatever the receiver queued meanwhile: old samples from the last
                // frequency must never be measured as the next one.
                kotlinx.coroutines.delay(SAVING_REST_MS)
                while (input.available() > 0) input.skip(input.available().toLong())
            }
            val what = listOfNotNull(
                freqsHz.size.takeIf { it > 0 }?.let { "$it freqs" },
                bands.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.label },
                "tire sensors".takeIf { tireSensors },
            ).joinToString(" + ")
            val learning = sweeps < WARMUP_SWEEPS || bandFloors.values.any { it.learning }
            onStatus(
                when {
                    learning -> "learning noise floor ($what)…"
                    freqsHz.isEmpty() -> "watching $what"
                    else -> "watching $what · busiest freq $busiest MHz %+.1f dB".format(Locale.US, busiestAbove)
                }
            )
        }
        return sweeps
    }

    /**
     * Mixes the target (IF_OFFSET_HZ above the tuned frequency) down to DC, low-passes it with a
     * boxcar average (~16 kHz wide, about one narrowband FM channel) and returns its power in dBFS.
     */
    private fun channelPowerDb(buf: ByteArray): Double {
        var acc = 0.0
        var blocks = 0
        var n = 0
        var i = 0
        while (i + 2 * DECIMATION <= buf.size) {
            var re = 0.0
            var im = 0.0
            repeat(DECIMATION) {
                val x = (buf[i].toInt() and 0xFF) - 127.5
                val y = (buf[i + 1].toInt() and 0xFF) - 127.5
                val c = LO_COS[n and LO_MASK]
                val s = LO_SIN[n and LO_MASK]
                re += x * c + y * s
                im += y * c - x * s
                i += 2
                n++
            }
            re /= DECIMATION
            im /= DECIMATION
            acc += re * re + im * im
            blocks++
        }
        return 10 * log10(acc / blocks / (127.5 * 127.5) + 1e-12)
    }

    companion object {
        private const val CMD_FREQ = 0x01
        private const val CMD_SAMPLE_RATE = 0x02
        private const val CMD_GAIN_MODE = 0x03
        private const val CMD_GAIN = 0x04
        private const val CMD_AGC = 0x08

        const val SAMPLE_RATE = 1_024_000
        private const val IF_OFFSET_HZ = 250_000L
        private const val DECIMATION = 64
        private const val SETTLE_BYTES = 196_608 // ~96 ms of IQ data
        private const val MEASURE_BYTES = 131_072 // ~64 ms of IQ data
        private const val WARMUP_SWEEPS = 5

        /**
         * Several tuning steps lighting up in one sweep, all only just over the line, is electrical
         * noise (a charger, heater lines, the car's wiring) lifting everything - a nearby radio shows
         * on one channel, and strongly.
         */
        fun isInterference(hits: List<ChannelFloors.Hit>, thresholdDb: Float): Boolean =
            hits.size >= 3 && hits.all { it.aboveDb < thresholdDb + 6 }
        /** Rest between sweeps while saving battery: roughly halves the work, with alerts still within seconds. */
        private const val SAVING_REST_MS = 4_000L
        /** Half a second of I/Q per decode, 6 per round: 3 s on 315 MHz each sweep. */
        private const val TIRE_CHUNK_BYTES = 1_024_000
        /** 0.5 s each: 5 s of listening per round (sensors send about every 15-60 s while driving). */
        private const val TIRE_LISTEN_CHUNKS = 10
        private const val TPMS_HZ = 315_000_000L
        /** Clean tire rounds (about 15 s each) before the gain steps back up. */
        private const val GAIN_UP_ROUNDS = 4
        /** Aircraft turn: ~3 s at 2.4 MS/s, in ~55 ms reads, after ~50 ms settling. */
        private const val ADSB_XFER = 262_144
        private const val ADSB_CHUNKS = 55
        private const val ADSB_SETTLE_BYTES = 245_760
        /** The R820T tuner's gain steps (tenths of a dB), highest last. */
        private val TIRE_GAINS = intArrayOf(0, 9, 14, 27, 37, 77, 87, 125, 144, 157, 166, 197, 207, 229, 254, 280, 297,
            328, 338, 364, 372, 386, 402, 421, 434, 439, 445, 480, 496)

        // IF_OFFSET_HZ / SAMPLE_RATE = 125/512, so the local oscillator repeats every 512 samples.
        private const val LO_LEN = 512
        private const val LO_MASK = LO_LEN - 1
        private val LO_COS = DoubleArray(LO_LEN) { cos(2 * PI * IF_OFFSET_HZ * it / SAMPLE_RATE) }
        private val LO_SIN = DoubleArray(LO_LEN) { sin(2 * PI * IF_OFFSET_HZ * it / SAMPLE_RATE) }
    }
}
