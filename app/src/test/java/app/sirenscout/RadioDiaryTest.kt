package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Test

class RadioDiaryTest {
    @Test
    fun `keeps three days`() {
        val now = 10L * 24 * 3600_000
        val lines = listOf("${now - 4L * 24 * 3600_000} old", "${now - 3600_000} recent", "$now newest")
        assertEquals(listOf("${now - 3600_000} recent", "$now newest"), RadioDiary.keep(lines, now))
    }
}
