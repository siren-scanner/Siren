package app.sirenscout

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SirenThemeTest {
    @Test
    fun `sunrise and sunset are about right`() {
        // Lincoln, Nebraska on Dec 1: sunrise about 7:30 AM, sunset about 5:00 PM (CST).
        val day = ZonedDateTime.of(2026, 12, 1, 12, 0, 0, 0, ZoneId.of("America/Chicago"))
        val (rise, set) = Sun.riseSet(40.81, -96.70, day)!!
        assertEquals(7.5, rise, 0.25)
        assertEquals(17.0, set, 0.25)
        // Above the Arctic Circle in December: no sunrise.
        assertNull(Sun.riseSet(78.2, 15.6, day))
    }

    @Test
    fun `auto picks daylight by day and midnight at night`() {
        assertEquals(ThemeChoice.DAYLIGHT, resolvedTheme(ThemeChoice.AUTO, daytime = true))
        assertEquals(ThemeChoice.MIDNIGHT, resolvedTheme(ThemeChoice.AUTO, daytime = false))
        assertEquals(ThemeChoice.CONTRAST, resolvedTheme(ThemeChoice.CONTRAST, daytime = true))
        assertTrue(ThemeChoice.entries.size == 6)
    }
}
