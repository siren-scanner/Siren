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

    @Test
    fun `devices recognised from Siren's logs`() {
        assertEquals("crosswalk button (accessible pedestrian signal)", DeviceGuesser.KNOWN_SERVICES["60054001-f97c-c5a3-9941-1c799c307ddf"]?.second)
        assertEquals("Chamberlain" to "myQ garage door opener", DeviceGuesser.KNOWN_SERVICES["26d91a37-c279-4d0f-96a1-532ce41ce0f6"])
        assertEquals("Govee", DeviceGuesser.UNOFFICIAL_MAKERS[0x8843]?.first)
        assertEquals("Commercial truck tracker (ELD) (MOTIVE)", guessTitle("MOTIVE · commercial truck tracker (ELD)"))
        assertEquals("Crosswalk button (accessible pedestrian signal)", guessTitle("crosswalk button (accessible pedestrian signal)"))
        assertEquals("Myq garage door opener (Chamberlain)".lowercase(), guessTitle("Chamberlain · myQ garage door opener").lowercase())
        fun d(guess: String) = Detection(Source.BLE, "4A:00:00:00:00:01", null, -70, null, 0, 0, 1, 0, -70, null, null, guess = guess)
        assertEquals(true, Everyday.isEveryday(d("Govee · smart light or sensor")))
        assertEquals(true, Everyday.isEveryday(d("crosswalk button (accessible pedestrian signal)")))
    }

    @Test
    fun `names that say what they are`() {
        assertEquals("crosswalk button (accessible pedestrian signal)", DeviceGuesser.nameKind("PH2-NB")?.second)
        assertEquals("crosswalk button (accessible pedestrian signal)", DeviceGuesser.nameKind("Phase4")?.second)
        assertEquals(null, DeviceGuesser.nameKind("Phil's iPhone"))
        assertEquals("Govee", DeviceGuesser.nameKind("Govee_H6159_1A2B")?.first)
        assertEquals("solar traffic sign or speed trailer", DeviceGuesser.nameKind("SolarTraffic-0042")?.second)
        assertEquals("Escort" to "radar detector", DeviceGuesser.nameKind("Redline 360c"))
        assertEquals("GM car hotspot", DeviceGuesser.wifi("00:00:00:00:00:01".replace("00:00:00", "4a:00:00"), "MyChevrolet 1A2B")?.substringAfter(" · "))
    }
}
