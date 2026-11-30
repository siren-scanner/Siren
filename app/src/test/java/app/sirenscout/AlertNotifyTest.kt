package app.sirenscout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertNotifyTest {
    @Test
    fun `every category has its notification setting, surveillance on its own`() {
        assertEquals(AlertNotify.Kind.SURVEILLANCE, AlertNotify.forCategory(Category.SURVEILLANCE))
        assertEquals(AlertNotify.Kind.POLICE, AlertNotify.forCategory(Category.POLICE))
        assertEquals(AlertNotify.Kind.OTHER, AlertNotify.forCategory(Category.FLEET))
        Category.entries.forEach { AlertNotify.forCategory(it) }
        // The settings list shows each label once.
        assertEquals(AlertNotify.Kind.entries.size, AlertNotify.Kind.entries.map { it.label }.toSet().size)
    }

    @Test
    fun `Flock heard nearby and plate readers on the map share one alert type`() {
        assertEquals(AlertNotify.Kind.SURVEILLANCE, AlertNotify.forCategory(Signatures.byId("flock")!!.category))
        assertEquals(AlertNotify.Kind.SURVEILLANCE, AlertNotify.forCamera(CameraKind.PLATE_READER))
        assertEquals(AlertNotify.Kind.SPEED_CAMERA, AlertNotify.forCamera(CameraKind.SPEED))
        assertEquals(AlertNotify.Kind.SPEED_CAMERA, AlertNotify.forCamera(CameraKind.RED_LIGHT))
    }

    @Test
    fun `old switches carry over, and any Flock switch that was off keeps Flock off`() {
        // Plate readers on the map were switched off; Flock heard nearby wasn't.
        val old = mapOf("notify_plate_reader" to false)
        val sounds = mapOf(AlertSound.Kind.CAMERA to false, AlertSound.Kind.OTHER to true, AlertSound.Kind.POLICE to true)
        val v = AlertNotify.migratedValues({ k, d -> old[k] ?: d }) { sounds[it] ?: true }
        assertEquals(false, v["notify_surveillance"])
        assertEquals(false, v["alert_sound_surveillance"])
        assertEquals(true, v["alert_sound_police"])
        assertEquals(true, v["alert_sound_following"])
        // Each alert gets its own sound switch.
        AlertNotify.Kind.entries.forEach { assertTrue(v.containsKey("alert_sound_${it.name.lowercase()}")) }
        // Nothing was off: nothing changes.
        val none = AlertNotify.migratedValues({ _, d -> d }) { true }
        assertEquals(true, none["notify_surveillance"]); assertEquals(true, none["alert_sound_surveillance"])
    }

    @Test
    fun `the aircraft feed is asked less often while it keeps failing`() {
        assertEquals(30_000L, Adsb.retryDelayMs(0, 30_000L))
        assertEquals(30_000L, Adsb.retryDelayMs(2, 30_000L))
        assertEquals(120_000L, Adsb.retryDelayMs(3, 30_000L))
        assertEquals(300_000L, Adsb.retryDelayMs(50, 30_000L))
    }
}
