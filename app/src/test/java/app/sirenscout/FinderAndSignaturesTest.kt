package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderAndSignaturesTest {
    private fun s(t: Long, r: Int) = Detections.Sample(t, r)

    @Test
    fun `warmer only after a few readings and by a clear margin`() {
        val h = FinderHunt()
        assertFalse(h.add(s(1_000, -80)))
        assertFalse(h.add(s(2_000, -75))) // still warming up
        assertFalse(h.add(s(3_000, -76)))
        assertFalse(h.add(s(4_000, -74))) // only 1 dB stronger
        assertTrue(h.add(s(5_000, -70)))  // 4 dB stronger than ever
        assertFalse(h.add(s(5_000, -60))) // same time again: ignored
        assertEquals(-70, h.best)
    }

    @Test
    fun `you passed it once the signal stays well below its best`() {
        val h = FinderHunt()
        listOf(-80, -75, -70, -62).forEachIndexed { i, r -> h.add(s(1_000L + i * 1_000, r)) } // best -62 at 4 s
        h.add(s(5_000, -66))
        assertNull(h.passedFor(6_000)) // too soon, and not far enough below
        h.add(s(7_000, -74)); h.add(s(8_000, -75)); h.add(s(9_000, -76)); h.add(s(10_000, -78))
        assertNotNull(h.passedFor(10_500))
        assertEquals(6_500L, h.passedFor(10_500))
        h.add(s(11_000, -60)) // back on it
        assertNull(h.passedFor(11_500))
    }

    @Test
    fun `beeps only on a fresh reading`() {
        val h = FinderHunt()
        h.add(s(1_000, -70))
        assertEquals(-70, h.fresh(2_000))
        assertNull(h.fresh(5_000))
    }

    @Test
    fun `new detections from RF Sentinel's list`() {
        assertEquals("invoxia", Signatures.match(Source.BLE, "12:34:56:78:9A:BC", "LWT100_0A1B")?.id)
        assertEquals(Category.TRACKER, Signatures.byId("invoxia")?.category)
        assertEquals("ptt-button", Signatures.match(Source.BLE, "12:34:56:78:9A:BC", "ASB1A2B3C")?.id)
        assertEquals("ptt-button", Signatures.match(Source.BLE, "12:34:56:78:9A:BC", "PTT-Z01")?.id)
        assertEquals("ptt-button", Signatures.match(Source.BLE, "12:34:56:78:9A:BC", null, serviceUuids = listOf("2320ae58-8394-4652-95f7-0a872ac0958f"))?.id)
        assertEquals("expresslrs", Signatures.match(Source.WIFI, "12:34:56:78:9A:BC", "ExpressLRS TX")?.id)
        assertNull(Signatures.match(Source.BLE, "12:34:56:78:9A:BC", "ASBESTOS")?.takeIf { it.id == "ptt-button" })
    }

    @Test
    fun `closeness colours`() {
        assertEquals(0xFFEF5350, closenessArgb(1.5))
        assertEquals(0xFFFF9800, closenessArgb(6.0))
        assertEquals(0xFFFFEB3B, closenessArgb(20.0))
        assertEquals(0xFF66BB6A, closenessArgb(80.0))
        assertNull(closenessArgb(null))
    }
}
