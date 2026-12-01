package app.sirenscout

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FatalCrashesTest {
    private fun gz(text: String) = ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { it.write(text.toByteArray()) } }.toByteArray()

    // Sorted by latitude, as the build script writes it. Two crashes 100 m apart on SR-41, one far away.
    private val file = """
        #siren-fatal-crashes 1 2020-2024
        40.10000	-96.90000	2021	3	99	1	CR-1
        40.48100	-96.96000	2024	4	17	1	SR-41
        40.48190	-96.96000	2022	11	8	2	SR-41
        bad line
    """.trimIndent() + "\n"

    @Test
    fun `reads the file, finds crashes by distance and groups close ones`() {
        val data = FatalCrashes.parse(gz(file).inputStream())
        assertEquals("2020-2024", data.years)
        assertEquals(3, data.lat.size)
        val near = FatalCrashes.near(data, 40.4814, -96.9606, 2_000.0)
        assertEquals(2, near.size)
        assertTrue(near.all { it.road == "SR-41" })
        assertEquals(setOf(2024, 2022), near.map { it.year }.toSet())
        assertEquals(2, near.first { it.year == 2022 }.killed)
        val places = FatalCrashes.places(near, data.years)
        assertEquals(1, places.size)
        assertEquals(2, places[0].count)
        assertEquals("fatal crashes on SR-41", places[0].what)
        assertTrue(places[0].isCrashes)
        // The far one is its own place, "fatal crash" (singular).
        val all = FatalCrashes.places(FatalCrashes.near(data, 40.3, -96.93, 50_000.0), data.years)
        assertEquals(listOf(1, 2), all.map { it.count }.sorted())
    }

    @Test
    fun `the real file is the right format`() {
        val f = java.io.File("../updates/data/fatal-crashes.txt.gz")
        if (!f.exists()) return // only on the build machine
        val data = f.inputStream().use(FatalCrashes::parse)
        assertTrue(data.lat.size > 100_000)
        // Wilber, Nebraska: the 2024 crash on Highway 41 about 4 miles away is in it.
        assertTrue(FatalCrashes.near(data, 40.4814, -96.9606, 10_000.0).any { it.road == "SR-41" && it.year == 2024 })
    }
}
