package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewFixesTest {
    @Test
    fun `car display reads bounded lines`() {
        val ok = "GET /abc/ HTTP/1.1\r\nHost: x\r\n\r\n".byteInputStream()
        assertEquals("GET /abc/ HTTP/1.1", CarDisplay.boundedLine(ok))
        assertEquals("Host: x", CarDisplay.boundedLine(ok))
        assertEquals("", CarDisplay.boundedLine(ok))
        // An endless line stops at the limit instead of filling memory.
        assertNull(CarDisplay.boundedLine(ByteArray(10_000) { 'a'.code.toByte() }.inputStream()))
    }

    @Test
    fun `real-address maker only for hidden networks`() {
        val named = DeviceGuesser.wifi("12:59:32:c7:30:52", "Bob's Phone")
        val hidden = DeviceGuesser.wifi("12:59:32:c7:30:52", null)
        assertFalse(named?.contains("hidden") == true)
        assertTrue(hidden?.contains("hidden Wi-Fi network") == true)
    }

    @Test
    fun `search keys come from the slow key function and stay stable`() {
        val (sid1, key1) = SearchTogether.keysFor("ABCD2345EF")
        val (sid2, key2) = SearchTogether.keysFor("ABCD2345EF")
        assertTrue(sid1.contentEquals(sid2))
        assertTrue(key1.encoded.contentEquals(key2.encoded))
        assertEquals(4, sid1.size)
        assertEquals(32, key1.encoded.size)
        assertFalse(SearchTogether.keysFor("ABCD2345EG").first.contentEquals(sid1))
    }
}
