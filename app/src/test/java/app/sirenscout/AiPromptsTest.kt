package app.sirenscout

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPromptsTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun at(h: Int, m: Int, day: Int = 30) = ZonedDateTime.of(2026, 11, day, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun d(name: String?, sig: String?, id: String = "4A:00:00:00:00:01", source: Source = Source.BLE, first: Long = at(15, 0)) =
        Detection(source, id, name, -80, sig?.let { Signatures.byId(it) }, first, first + 120_000, 3, 0, -70, null, null)

    @Test
    fun `history question becomes filters`() {
        val f = AiPrompts.parseHistoryQuery(
            "words: none\nfrom: 2026-11-29 12:00\nto: 2026-11-29 17:00\ntypes: police, glasses", zone,
        )!!
        assertEquals(HistoryRange.CUSTOM, f.range)
        assertEquals(at(12, 0, 29), f.customFrom)
        assertEquals(at(17, 0, 29), f.customTo)
        assertEquals(setOf(HistoryKind.POLICE, HistoryKind.GLASSES), f.kinds)
        assertEquals("", f.query)
    }

    @Test
    fun `history answer with markdown, swapped times and plural types still reads`() {
        val f = AiPrompts.parseHistoryQuery("**words:** Axon\n**from:** 2026-11-30 18:00\n**to:** 2026-11-30 08:00\n**types:** trackers", zone)!!
        assertEquals("Axon", f.query)
        assertEquals(at(8, 0), f.customFrom)
        assertEquals(at(18, 0), f.customTo)
        assertEquals(setOf(HistoryKind.TRACKER), f.kinds)
    }

    @Test
    fun `history answer with nothing usable gives no filter`() {
        assertNull(AiPrompts.parseHistoryQuery("words: none\nfrom: none\nto: none\ntypes: all", zone))
        assertNull(AiPrompts.parseHistoryQuery("Sorry, I can't help with that.", zone))
    }

    @Test
    fun `history prompt carries today's date`() {
        assertTrue(AiPrompts.historyQuery("police yesterday", at(20, 50), zone).contains("2026-11-30 20:50"))
    }

    @Test
    fun `summary counts devices once and never lists them`() {
        val axon = d("x", "axon", id = "4A:00:00:00:00:01", first = at(16, 0))
        val t = AiPrompts.tally(
            listOf(
                axon, axon.copy(firstSeen = at(16, 5)),                    // same device twice: counts once
                d(null, "motorola-solutions", id = "4A:00:00:00:00:02"),  // low-confidence police
                d(null, "flock", id = "4A:00:00:00:00:03"),
                d(null, "camera-glasses", id = "4A:00:00:00:00:04"),
                d(null, "tracker-apple", id = "4A:00:00:00:00:05"),              // tracker passing by: not an alert
                d("LE-Speaker", null, id = "4A:00:00:00:00:06"),
            ),
            from = at(15, 0), to = at(15, 45),
        )
        assertEquals(2, t.police)
        assertEquals(1, t.policeSure)
        assertEquals(2, t.otherAlerts)
        assertEquals(1, t.ordinary)
        assertEquals(45, t.minutes)
        val prompt = AiPrompts.historySummary(t, "this drive")
        assertTrue(prompt.contains("Police equipment: 2 (1 fairly certain, 1 only possible)"))
        assertTrue(prompt.contains("this drive"))
        assertFalse(prompt.contains("4A:00")) // no addresses or names handed to the model
        assertFalse(prompt.contains("LE-Speaker"))
    }

    @Test
    fun `watch rule draft must fit the device`() {
        val cam = d("V300_9BKG0102", "motorola-video", source = Source.WIFI, id = "BC:FD:0C:E1:70:F7")
        val r = AiPrompts.parseWatchRule("kind: name_contains\nvalue: V300_\nlabel: WatchGuard body camera\ncategory: police", cam)!!
        assertEquals(WatchRule.Kind.NAME_CONTAINS, r.kind)
        assertEquals("V300_", r.value)
        assertEquals(Category.POLICE, r.category)
        // A part that isn't in the name falls back to the exact name.
        val bad = AiPrompts.parseWatchRule("kind: name_contains\nvalue: Axon\nlabel: Body cam\ncategory: police", cam)!!
        assertEquals(WatchRule.Kind.NAME_EXACT, bad.kind)
        assertEquals("V300_9BKG0102", bad.value)
        // A prefix that isn't this device's falls back to its real one.
        val p = AiPrompts.parseWatchRule("kind: prefix\nvalue: 00:11:22\nlabel: Router\ncategory: fleet", cam)!!
        assertEquals("BC:FD:0C", p.value)
        assertNull(AiPrompts.parseWatchRule("I am not sure.", cam))
    }

    @Test
    fun `second opinions read back by number, junk ignored`() {
        val m = AiPrompts.parseSecondOpinion(
            "1 | business | Storage company name\n2 | VEHICLE | Unit number\n7 | home | out of range\nnonsense", 3,
        )
        assertEquals(AiPrompts.Verdict.BUSINESS, m[1]?.first)
        assertEquals(AiPrompts.Verdict.VEHICLE, m[2]?.first)
        assertFalse(7 in m)
    }

    @Test
    fun `only weak police and fleet matches get a second opinion`() {
        assertTrue(AiSecondOpinion.weak(Signatures.byId("motorola-solutions"), "MOTO-1234"))
        assertFalse(AiSecondOpinion.weak(Signatures.byId("axon"), "AXON-1"))       // high confidence
        assertFalse(AiSecondOpinion.weak(Signatures.byId("motorola-solutions"), null)) // nothing to judge
        assertEquals(
            AiSecondOpinion.key(Signatures.byId("cradlepoint")!!, "Unit 12"),
            AiSecondOpinion.key(Signatures.byId("cradlepoint")!!, "unit 15"),
        )
    }

    @Test
    fun `police facts list nearest calls and hotspot patterns`() {
        val calls = listOf(
            PoliceData.LiveCall("f", "1", 30.0, -89.0, "Traffic stop", "On scene", "3:10 PM", "100 Main St"),
            PoliceData.LiveCall("f", "2", 30.1, -89.0, "Burglary", null, null, "5 Oak Ave"),
        )
        val spots = listOf(PoliceData.Hotspot("f", 30.0, -89.0, 40, "7-9 AM", "in the last 90 days", "stops"))
        val facts = AiPrompts.policeFacts(calls, spots, { lat, _ -> if (lat == 30.0) 100.0 else 5000.0 })
        assertTrue(facts[0].contains("Traffic stop"))
        assertTrue(facts.last().contains("traffic-stop hotspots"))
    }
}
