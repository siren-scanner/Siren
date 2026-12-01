package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplitAlertsTest {
    private val meta = listOf(0x01AB)
    private val feb8 = listOf("0000feb8-0000-1000-8000-00805f9b34fb")

    @Test
    fun `Quest headsets aren't camera glasses, Meta glasses still are`() {
        assertNull(Signatures.match(Source.BLE, "4A:00:00:00:00:01", "Quest 3S", serviceUuids = feb8))
        assertNull(Signatures.match(Source.BLE, "4A:00:00:00:00:01", "Meta Quest 3", manufacturerIds = meta))
        assertEquals("meta-device", Signatures.match(Source.BLE, "4A:00:00:00:00:01", null, serviceUuids = feb8)?.id)
        assertEquals(Category.GLASSES, Signatures.match(Source.BLE, "4A:00:00:00:00:01", "Ray-Ban Meta", manufacturerIds = listOf(0x0D53))?.category)
        assertEquals(true, DeviceGuesser.isQuest("Quest 3S"))
        assertEquals(false, DeviceGuesser.isQuest("Questar"))
    }

    @Test
    fun `glasses and skimmers have their own alerts`() {
        assertEquals(AlertNotify.Kind.GLASSES, AlertNotify.forCategory(Category.GLASSES))
        assertEquals(AlertNotify.Kind.SKIMMER, AlertNotify.forCategory(Category.SKIMMER))
    }

    @Test
    fun `Inseego home box is never a vehicle router once its name is known`() {
        assertNull(Signatures.match(Source.WIFI, "e0:86:14:00:00:01", "FX3100-0001"))
    }

    private fun d(id: String, sig: String, rssi: Int) =
        Detection(Source.BLE, id, null, rssi, Signatures.byId(sig), 0, 0, 1, 0, rssi, null, null)

    @Test
    fun `only emergency gear makes the red emergency headline`() {
        val glasses = d("A", "camera-glasses", -60)
        val axon = d("B", "axon", -90)
        assertEquals("Camera glasses nearby", AlertHeadline.title(listOf(glasses)))
        assertEquals(false, AlertHeadline.isEmergency(AlertHeadline.lead(listOf(glasses))?.signature?.category))
        assertEquals("Emergency equipment nearby (1)", AlertHeadline.title(listOf(glasses, axon)))
        assertEquals(axon, AlertHeadline.lead(listOf(glasses, axon))) // weaker, but it's the one that matters
        assertEquals("Also: camera glasses", AlertHeadline.others(listOf(glasses, axon)))
        assertEquals("Possible card skimmer nearby", AlertHeadline.title(listOf(d("C", "card-skimmer", -50))))
    }
}
