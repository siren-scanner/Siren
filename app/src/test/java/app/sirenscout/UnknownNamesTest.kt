package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnknownNamesTest {
    private fun tlv(type: Int, text: String): ByteArray {
        val b = text.toByteArray()
        return byteArrayOf((type shr 8).toByte(), type.toByte(), (b.size shr 8).toByte(), b.size.toByte()) + b
    }
    private val wpsHeader = byteArrayOf(0x00, 0x50, 0xF2.toByte(), 0x04)

    @Test
    fun `reads maker and model from a WPS element`() {
        val w = Wps.parse(wpsHeader + tlv(0x1044, "\u0002") + tlv(0x1021, "Roku, Inc.") + tlv(0x1023, "Roku Express") + tlv(0x1024, "3930"))!!
        assertEquals("Roku, Inc.", w.manufacturer)
        assertEquals("Roku Express 3930", w.modelText)
        // Placeholder values are dropped; nothing useful left means no result.
        assertNull(Wps.parse(wpsHeader + tlv(0x1021, "Manufacturer") + tlv(0x1023, "123456")))
        // Other vendor elements aren't WPS.
        assertNull(Wps.parse(byteArrayOf(0x00, 0x17, 0xF2.toByte(), 0x06) + tlv(0x1021, "x")))
        // A truncated attribute stops the reading without crashing.
        assertEquals("Acme", Wps.parse(wpsHeader + tlv(0x1021, "Acme") + byteArrayOf(0x10, 0x23, 0x00, 0x40, 0x41))!!.manufacturer)
    }

    @Test
    fun `made-up router addresses give their real one`() {
        assertEquals("10:59:32:c7:30:52", DeviceGuesser.realAddress("12:59:32:c7:30:52"))
        assertEquals("f8:3e:f7:0f:ac:09", DeviceGuesser.realAddress("f8:3e:f7:0f:ac:09"))
        assertEquals("Roku", DeviceGuesser.tidyMaker("Roku, Inc."))
    }

    @Test
    fun `plain names instead of unknown device`() {
        assertEquals("Hidden Wi-Fi network (Roku)", guessTitle("Roku · hidden Wi-Fi network (UNK)"))
        assertEquals("Hidden Wi-Fi network", guessTitle("hidden Wi-Fi network"))
        assertEquals("Samsung Electronics device", guessTitle("Samsung Electronics (UNK)"))
        assertEquals("AirTag / Find My (Apple)", guessTitle("Apple · AirTag / Find My"))
        assertEquals("iPhone / iPad (Apple)", guessTitle("Apple · iPhone / iPad"))
        fun d(source: Source, name: String?) = Detection(source, "4A:00:00:00:00:01", name, -70, null, 0, 0, 1, 0, -70, null, null)
        assertEquals("Hidden Wi-Fi network", unidentifiedTitle(d(Source.WIFI, null)))
        assertEquals("Bluetooth LE device", unidentifiedTitle(d(Source.BLE, null)))
        assertEquals("Bluetooth device (no name)", unidentifiedTitle(d(Source.BT_CLASSIC, null)))
        assertEquals("Bluetooth LE device", d(Source.BLE, null).title)
    }
}
