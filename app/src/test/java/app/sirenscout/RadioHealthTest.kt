package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RadioHealthTest {
    private val analyzer = BandAnalyzer(RtlTcpMonitor.SAMPLE_RATE)

    private fun noise(seed: Int): ByteArray {
        val r = Random(seed)
        return ByteArray(RtlTcpMonitor.SAMPLE_RATE / 8 * 2) { (127 + r.nextInt(-6, 7)).toByte() }
    }

    @Test
    fun `no channel is measured by two steps`() {
        for (band in listOf(Bands.PS_700, Bands.NPSPAC, Bands.SHARED_800)) {
            val seen = HashMap<Long, Int>()
            for (c in analyzer.steps(band)) analyzer.channelPowers(noise(1), c, band).keys.forEach { seen.merge(it, 1, Int::plus) }
            assertTrue("${band.id}: a channel was split between steps", seen.values.all { it == 1 })
        }
    }

    @Test
    fun `plain noise never alerts after the seam fix`() {
        val band = Bands.SHARED_800
        val floors = ChannelFloors(12f)
        var hits = 0
        repeat(40) { sweep -> for (c in analyzer.steps(band)) if (floors.update(analyzer.channelPowers(noise(sweep * 100 + c.hashCode()), c, band)) != null) hits++ }
        assertEquals(0, hits)
    }

    @Test
    fun `a channel lit for minutes is learned as background`() {
        var steady = 0
        val floors = ChannelFloors(10f, warmupSweeps = 1, steadySweeps = 5) { steady++ }
        floors.update(mapOf(1L to -60.0)); floors.update(mapOf(1L to -60.0))
        val hits = (1..12).count { floors.update(mapOf(1L to -40.0)) != null }
        assertEquals(4, hits)
        assertEquals(1, steady)
    }

    @Test
    fun `several weak jumps at once are interference, one strong one is a radio`() {
        fun h(db: Double) = ChannelFloors.Hit(1, -50.0, db)
        assertTrue(RtlTcpMonitor.isInterference(listOf(h(16.0), h(17.0), h(15.5)), 15f))
        assertFalse(RtlTcpMonitor.isInterference(listOf(h(30.0)), 15f))
        assertFalse(RtlTcpMonitor.isInterference(listOf(h(16.0), h(35.0), h(16.0)), 15f))
    }

    private fun stats(sweeps: Int = 100, moving: Double = 0.0, dropouts: Int = 0, steady: Int = 0, bursts: Int = 0, frames: Int = 0) =
        RadioCheck.Stats(30.0, moving, sweeps, 0, 1, dropouts, 0, 0, (1..steady).associate { it.toLong() to 1 }, bursts, frames, 0, null)
    private val on = RadioCheck.Settings(radioOn = true, bandsOn = true, tiresOn = true, thresholdDb = 15f)

    @Test
    fun `check-up sorts normal, suggestions and bugs`() {
        assertEquals(listOf(RadioCheck.Level.OK), RadioCheck.findings(stats(), on).map { it.level })
        assertEquals(RadioCheck.Fix.THRESHOLD_15, RadioCheck.findings(stats(), on.copy(thresholdDb = 12f)).single().fix)
        assertTrue(RadioCheck.wantsReport(RadioCheck.findings(stats(steady = 3), on)))
        assertTrue(RadioCheck.wantsReport(RadioCheck.findings(stats(moving = 20.0, bursts = 50), on)))
        val noTires = RadioCheck.findings(stats(moving = 20.0, bursts = 2), on)
        assertFalse(RadioCheck.wantsReport(noTires))
        assertEquals(RadioCheck.Fix.SETUP_GUIDE, noTires.single().fix)
        assertTrue(RadioCheck.findings(stats(), on.copy(radioOn = false)).isEmpty())
        val unplugged = RadioCheck.findings(stats(sweeps = 0).copy(lastError = "ConnectException: failed to connect: ECONNREFUSED"), on)
        assertEquals("Dongle not connected", unplugged.single().title)
        assertFalse(RadioCheck.wantsReport(unplugged))
    }

    @Test
    fun `watched frequencies take names, excluded ranges parse`() {
        val text = "154.4300 County fire\n155.475, 460.250\n851.0125 mhz Sheriff dispatch"
        assertEquals(listOf(154_430_000L, 155_475_000L, 460_250_000L, 851_012_500L), RfText.frequencies(text))
        assertEquals(mapOf(154_430_000L to "County fire", 851_012_500L to "Sheriff dispatch"), RfText.names(text))
        assertEquals(listOf(809_500_000L..810_000_000L, 462_000_000L..469_000_000L), RfText.ranges("809.5-810 utility\n469 to 462 business\njunk"))
    }

    @Test
    fun `closer and moving away`() {
        RadioTrend.clear()
        assertEquals(RadioTrend.Trend.SAME, RadioTrend.update("b", 15.0, 0))
        assertEquals(RadioTrend.Trend.CLOSER, RadioTrend.update("b", 22.0, 10_000))
        assertEquals(RadioTrend.Trend.AWAY, RadioTrend.update("b", 15.0, 20_000))
        assertEquals(RadioTrend.Trend.SAME, RadioTrend.update("b", 30.0, 500_000)) // too long ago to compare
    }

    @Test
    fun `a handset's time-slot rhythm is told from a steady carrier`() {
        val g = 2.0
        // 64 ms: on for ~28 ms (14 steps) in a 60 ms frame at +30 dB, else noise.
        val handset = FloatArray(32) { if (it in 4 until 18) 30f else 1f }
        val carrier = FloatArray(32) { 30f }
        assertTrue(SlotRhythm.isHandset(handset, g))
        assertFalse(SlotRhythm.isHandset(carrier, g))
    }

    @Test
    fun `FirstNet band uses wide channels and still steps cleanly`() {
        val seen = HashMap<Long, Int>()
        for (c in analyzer.steps(Bands.FIRSTNET)) analyzer.channelPowers(noise(3), c, Bands.FIRSTNET).keys.forEach { seen.merge(it, 1, Int::plus) }
        assertTrue(seen.values.all { it == 1 })
        assertTrue(seen.keys.all { (it - Bands.FIRSTNET.loHz - 100_000) % 200_000 == 0L })
    }
}
