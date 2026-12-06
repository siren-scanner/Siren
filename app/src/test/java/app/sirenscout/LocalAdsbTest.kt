package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalAdsbTest {
    private fun frame(hex: String): ModeS.Frame {
        val b = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val icao = ((b[1].toInt() and 0xff) shl 16) or ((b[2].toInt() and 0xff) shl 8) or (b[3].toInt() and 0xff)
        return ModeS.Frame(b, icao, 100)
    }

    @Test
    fun `an even and odd position pair gives the aircraft's position`() {
        LocalAdsb.clear()
        // dump1090's classic example pair: aircraft 40621D near 52.2572, 3.9194.
        LocalAdsb.add(frame("8D40621D58C386435CC412692AD6"), 1_000, null, null) // odd
        LocalAdsb.add(frame("8D40621D58C382D690C8AC2863A7"), 2_000, null, null) // even, newest
        val a = LocalAdsb.located(3_000).single()
        assertEquals("40621d", a.hex)
        assertEquals(52.2572, a.lat, 0.001)
        assertEquals(3.9194, a.lon, 0.001)
        assertEquals(38000, a.altitudeFt)
    }

    @Test
    fun `heard without a position is listed apart, and old aircraft drop`() {
        LocalAdsb.clear()
        LocalAdsb.add(frame("8D40621D58C382D690C8AC2863A7"), 1_000, null, null) // even only: no position yet
        assertTrue(LocalAdsb.located(2_000).isEmpty())
        assertEquals("40621d", LocalAdsb.unlocated(2_000).single().first)
        LocalAdsb.prune(1_000 + LocalAdsb.STALE_MS + 1)
        assertTrue(LocalAdsb.unlocated(1_000 + LocalAdsb.STALE_MS + 1).isEmpty())
    }
}

class HotspotTimeTest {
    private fun spot(hours: List<Int>?) = PoliceData.Hotspot("f", 0.0, 0.0, 20, null, "", "stops", hours = hours)

    @Test
    fun `alerts only near the hours stops happen`() {
        val h = MutableList(24) { 0 }.also { it[8] = 6; it[9] = 6; it[17] = 1 } // mornings
        assertTrue(PoliceData.likelyAt(spot(h), 9).first)
        assertTrue(PoliceData.likelyAt(spot(h), 7).first)
        assertTrue(!PoliceData.likelyAt(spot(h), 17).first)
        assertTrue(!PoliceData.likelyAt(spot(h), 2).first)
        assertTrue(PoliceData.likelyAt(spot(null), 2).first) // no times: always
    }
}
