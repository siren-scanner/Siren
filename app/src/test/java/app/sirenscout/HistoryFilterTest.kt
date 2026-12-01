package app.sirenscout

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFilterTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun at(h: Int, m: Int, day: Int = 30) = ZonedDateTime.of(2026, 11, day, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val now = at(20, 50)

    private fun d(first: Long, last: Long, name: String? = null, sig: Signature? = null, guess: String? = null) =
        Detection(Source.BLE, "4A:00:00:00:00:01", name, -90, sig, first, last, 2, 0, -90, null, null, guess = guess)

    private val quest = d(at(15, 28), at(15, 29), "Quest 3S", Signatures.byId("meta-device"), "Meta Platforms")
    private val axon = d(at(7, 0), at(7, 5), null, Signatures.byId("axon"))
    private val plain = d(at(15, 10), at(15, 40), "LE-Thrash Cans")

    @Test
    fun `custom time range keeps encounters overlapping it`() {
        val f = HistoryFilter(range = HistoryRange.CUSTOM, customFrom = at(15, 0), customTo = at(15, 30))
        assertTrue(f.matches(quest, now, zone = zone))
        assertTrue(f.matches(plain, now, zone = zone)) // started before, still there
        assertFalse(f.matches(axon, now, zone = zone))
    }

    @Test
    fun `yesterday and today windows`() {
        val yesterday = d(at(12, 0, day = 29), at(12, 1, day = 29))
        assertTrue(HistoryFilter(range = HistoryRange.YESTERDAY).matches(yesterday, now, zone = zone))
        assertFalse(HistoryFilter(range = HistoryRange.TODAY).matches(yesterday, now, zone = zone))
        assertTrue(HistoryFilter(range = HistoryRange.TODAY).matches(quest, now, zone = zone))
        assertEquals(now - 3_600_000L, HistoryFilter(range = HistoryRange.HOUR).window(now, zone).first)
    }

    @Test
    fun `search looks at name, maker, signature and AI text, all words must match`() {
        assertTrue(HistoryFilter(query = "quest").matches(quest, now))
        assertTrue(HistoryFilter(query = "meta camera glasses").matches(quest, now)) // maker + signature label
        assertTrue(HistoryFilter(query = "4a:00:00").matches(quest, now))
        assertFalse(HistoryFilter(query = "meta police").matches(quest, now))
        assertTrue(HistoryFilter(query = "speaker").matches(plain, now, aiText = "Bluetooth speaker consumer"))
    }

    @Test
    fun `alert type chips`() {
        val police = HistoryFilter(kinds = setOf(HistoryKind.POLICE))
        assertTrue(police.matches(axon, now))
        assertFalse(police.matches(quest, now))
        assertTrue(HistoryFilter(kinds = setOf(HistoryKind.GLASSES, HistoryKind.UNMATCHED)).matches(plain, now))
        assertTrue(HistoryFilter(kinds = setOf(HistoryKind.GLASSES)).matches(quest, now))
    }
}
