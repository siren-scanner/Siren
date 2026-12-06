package app.sirenscout

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

/** The identifiers and features added after RF Sentinel's (made-up addresses and names). */
class RfSentinelIdeasTest {
    private val t0 = 1_000_000_000_000L
    @After fun tearDown() { Detections.clear(); PlaceWatch.stop(); PoliceCars.clear() }

    private fun uuid(short: Int) = "%08x-0000-1000-8000-00805f9b34fb".format(short)

    @Test
    fun `new identifiers match`() {
        assertEquals("axon", Signatures.match(Source.BLE, "4A:00:00:00:00:01", null, serviceUuids = listOf(uuid(0xFC81)))?.id)
        assertEquals("axon", Signatures.match(Source.BLE, "4A:00:00:00:00:01", null, manufacturerIds = listOf(0x034D))?.id)
        assertEquals("axon", Signatures.match(Source.WIFI, "4A:00:00:00:00:01", "AB3-X1234")?.id)
        // The body-cam tag hidden in the broadcast, also stored reversed.
        assertEquals("axon", Signatures.match(Source.BLE, "4A:00:00:00:00:01", null, payload = "\\u0002\\u0001BWCDEVICE".toByteArray())?.id)
        assertEquals("axon", Signatures.match(Source.BLE, "4A:00:00:00:00:01", null, payload = "ECIVEDCWB".toByteArray())?.id)
        assertEquals("camera-glasses", Signatures.match(Source.BLE, "4A:00:00:00:00:01", null, manufacturerIds = listOf(0x0D53))?.id)
        assertEquals("card-skimmer", Signatures.match(Source.BT_CLASSIC, "00:00:00:00:00:01", "HC-05")?.id)
        assertNull(Signatures.match(Source.BT_CLASSIC, "00:00:00:00:00:01", "HC-05 garage door"))
        assertEquals("flock", Signatures.match(Source.WIFI, "B4:1E:52:00:00:01", "x")?.id)
        assertEquals("phone-forensics", Signatures.match(Source.WIFI, "70:B3:D5:71:F0:01", "x")?.id)
        assertEquals("ptt-button", Signatures.match(Source.BLE, "4A:00:00:00:00:01", "PTT-Z01")?.id)
        assertEquals(Category.SKIMMER, Signatures.byId("card-skimmer")?.category)
        assertEquals(Category.GLASSES, Signatures.byId("camera-glasses")?.category)
        assertEquals(Trackers.SMARTTAG, Trackers.classify(emptyMap(), mapOf(0xFD59 to byteArrayOf(1)), emptySet()))
    }

    private fun ble(addr: String, at: Long, rssi: Int = -60, name: String? = "Buds", ad: String = "maker 0x0075; services FD69") =
        Detections.record(Source.BLE, addr, name, rssi, null, false, null, adSummary = ad, now = at)

    @Test
    fun `a device that switches address carries on as the same encounter`() {
        ble("4A:00:00:00:00:01", t0)
        ble("4A:00:00:00:00:01", t0 + 60_000)
        ble("5B:00:00:00:00:02", t0 + 65_000) // quiet 5 s, then a new address with the same fingerprint
        val items = Detections.items.value
        assertEquals(setOf("BLE|5B:00:00:00:00:02"), items.keys)
        val d = items.getValue("BLE|5B:00:00:00:00:02")
        assertEquals(t0, d.firstSeen)
        assertEquals(3, d.count)
        assertEquals("BLE|4A:00:00:00:00:01|$t0", d.uid)
        assertEquals(listOf("4A:00:00:00:00:01"), d.previousIds)
    }

    @Test
    fun `look-alikes, still-heard devices and big signal jumps aren't linked`() {
        ble("4A:00:00:00:00:01", t0); ble("4A:00:00:00:00:03", t0) // two identical devices went quiet
        ble("5B:00:00:00:00:02", t0 + 5_000)
        assertEquals(3, Detections.items.value.size)
        Detections.clear()
        ble("4A:00:00:00:00:01", t0)
        ble("5B:00:00:00:00:02", t0 + 1_000) // the first one was heard just now: two devices
        assertEquals(2, Detections.items.value.size)
        Detections.clear()
        ble("4A:00:00:00:00:01", t0, rssi = -40)
        ble("5B:00:00:00:00:02", t0 + 5_000, rssi = -90)
        assertEquals(2, Detections.items.value.size)
    }

    @Test
    fun `police gear whose signals move together is one vehicle`() {
        fun d(id: String, sig: String) = Detection(Source.BLE, id, null, -60, Signatures.byId(sig), t0, t0 + 60_000, 30, 0, -50, null, null)
        val cam = d("4A:00:00:00:00:01", "axon"); val router = d("4A:00:00:00:00:02", "cradlepoint"); val other = d("4A:00:00:00:00:03", "digital-ally")
        // A car driving past: rises then falls; the third device moves on its own.
        val curve = listOf(-90, -80, -70, -60, -55, -60, -70, -80, -90, -95)
        val samples = mapOf(
            cam.key to curve.mapIndexed { i, r -> Detections.Sample(t0 + 40_000 + i * 2_000L, r) },
            router.key to curve.mapIndexed { i, r -> Detections.Sample(t0 + 40_500 + i * 2_000L, r - 8) },
            other.key to curve.mapIndexed { i, r -> Detections.Sample(t0 + 40_000 + i * 2_000L, -145 - r) }, // fades as they peak
        )
        val groups = PoliceCars.find(listOf(cam, router, other), { samples[it].orEmpty() }, t0 + 60_000)
        assertEquals(1, groups.size)
        assertEquals(setOf(cam.key, router.key), groups.single().members.map { it.key }.toSet())
        // Two routers (no police gear) never make a police car.
        val router2 = d("4A:00:00:00:00:04", "peplink")
        val s2 = mapOf(router.key to samples.getValue(router.key), router2.key to samples.getValue(cam.key))
        assertTrue(PoliceCars.find(listOf(router, router2), { s2[it].orEmpty() }, t0 + 60_000).isEmpty())
    }

    @Test
    fun `watch this place learns, then reports new, gone and back`() {
        fun det(id: String, at: Long, name: String? = null, src: Source = Source.WIFI) =
            Detection(src, id, name, -60, null, at, at, 1, 0, -60, null, null, adSummary = if (src == Source.BLE) "maker 0x004C" else null)
        PlaceWatch.start(t0)
        PlaceWatch.update(listOf(det("10:00:00:00:00:01", t0 + 1_000), det("4A:00:00:00:00:01", t0 + 1_000, "Phone", Source.BLE)), t0 + 1_000)
        // The phone stays around through the learning minutes.
        PlaceWatch.update(listOf(det("4A:00:00:00:00:01", t0 + PlaceWatch.LEARN_MS - 1_000, "Phone", Source.BLE)), t0 + PlaceWatch.LEARN_MS - 1_000)
        val later = t0 + PlaceWatch.LEARN_MS + 60_000
        // The phone switched address (same fingerprint): not new. A new network is.
        val fresh = PlaceWatch.update(listOf(det("5B:00:00:00:00:09", later, "Phone", Source.BLE), det("20:00:00:00:00:02", later)), later)
        assertEquals(listOf("WIFI|20:00:00:00:00:02"), fresh.map { it.key })
        val s = PlaceWatch.state.value!!
        assertEquals(listOf("WIFI|10:00:00:00:00:01"), s.gone(later + PlaceWatch.GONE_MS).map { it.key })
        val back = later + PlaceWatch.GONE_MS + 60_000
        PlaceWatch.update(listOf(det("10:00:00:00:00:01", back)), back)
        assertEquals(setOf("WIFI|10:00:00:00:00:01"), PlaceWatch.state.value!!.back.keys)
    }

    @Test
    fun `a police vehicle that breaks up and re-forms alerts once`() {
        fun d(id: String, sig: String) = Detection(Source.BLE, id, null, -60, Signatures.byId(sig), t0, t0 + 60_000, 30, 0, -50, null, null)
        val cam = d("4A:00:00:00:00:11", "axon"); val router = d("4A:00:00:00:00:12", "cradlepoint")
        val curve = listOf(-90, -80, -70, -60, -55, -60, -70, -80, -90, -95)
        val samples = mapOf(
            cam.key to curve.mapIndexed { i, r -> Detections.Sample(t0 + 40_000 + i * 2_000L, r) },
            router.key to curve.mapIndexed { i, r -> Detections.Sample(t0 + 40_500 + i * 2_000L, r - 8) },
        )
        val now = t0 + 60_000
        assertEquals(1, PoliceCars.update(listOf(cam, router), { samples[it].orEmpty() }, now).size)
        assertEquals(0, PoliceCars.update(listOf(cam), { samples[it].orEmpty() }, now + 5_000).size) // broke up
        assertEquals(0, PoliceCars.update(listOf(cam, router), { samples[it].orEmpty() }, now + 10_000).size) // re-formed: same car
    }

    @Test
    fun `snooze shows whole minutes left and ends on time, mute this lasts 30 minutes`() {
        val now = 1_000_000_000L
        assertEquals(null, Snooze.minutesLeft(0L, now))
        assertEquals(30L, Snooze.minutesLeft(now + 30 * 60_000L, now))
        assertEquals(1L, Snooze.minutesLeft(now + 1_000L, now)) // rounds up
        assertEquals(-1L, Snooze.minutesLeft(Snooze.FOREVER, now))
        assertTrue(Snooze.isActive(Snooze.FOREVER, now))
        assertFalse(Snooze.isActive(now - 1, now))
        Snooze.muteDevice("BLE|02:00:00:00:00:01", now)
        assertTrue(Snooze.deviceMuted("BLE|02:00:00:00:00:01", now + 29 * 60_000L))
        assertFalse(Snooze.deviceMuted("BLE|02:00:00:00:00:01", now + 31 * 60_000L))
        assertFalse(Snooze.deviceMuted("BLE|02:00:00:00:00:02", now))
        assertFalse(Snooze.deviceMuted(null, now))
    }

    @Test
    fun `widget headline shows the threat level`() {
        assertEquals("Siren · not scanning", Threat(false, 0, 0, 0, null).headline)
        assertEquals("Tap \u25B6 to start", Threat(false, 0, 0, 0, null).counts)
        assertEquals("\u2713 All clear", Threat(true, 40, 2, 0, null).headline)
        assertEquals("40 nearby · 2 flagged", Threat(true, 40, 2, 0, null).counts)
        assertEquals("\u26A0 Police equipment (+2)", Threat(true, 40, 5, 3, "Police equipment").headline)
    }

    @Test
    fun `car start - starts on the chosen car, stops only a scan the car started`() {
        val car = setOf("02:11:22:33:44:55")
        fun d(addr: String, connected: Boolean, running: Boolean, byCar: Boolean, enabled: Boolean = true) =
            CarStart.decide(enabled, car, addr, connected, running, byCar)
        assertEquals(CarStart.Action.START, d("02:11:22:33:44:55", connected = true, running = false, byCar = false))
        assertEquals(CarStart.Action.START, d("02:11:22:33:44:55".lowercase(), connected = true, running = false, byCar = false))
        assertEquals(CarStart.Action.NOTHING, d("02:99:99:99:99:99", connected = true, running = false, byCar = false)) // headphones
        assertEquals(CarStart.Action.NOTHING, d("02:11:22:33:44:55", connected = true, running = false, byCar = false, enabled = false))
        assertEquals(CarStart.Action.NOTHING, d("02:11:22:33:44:55", connected = true, running = true, byCar = false)) // already scanning
        assertEquals(CarStart.Action.STOP, d("02:11:22:33:44:55", connected = false, running = true, byCar = true))
        assertEquals(CarStart.Action.NOTHING, d("02:11:22:33:44:55", connected = false, running = true, byCar = false)) // started by hand
    }

    @Test
    fun `keeps turning up at three places along the way alerts once, a fixed spot passed twice does not`() {
        val p = PlaceFollow()
        val t0 = 1_000_000_000L
        // Made-up spots about 2 km apart, heard with gaps of 20 minutes.
        p.heard("tag-1", t0, 10.000, 20.000)
        p.heard("tag-1", t0 + 20 * 60_000L, 10.018, 20.000)
        assertEquals(0, p.follower("tag-1", t0 + 20 * 60_000L, 10 * 60_000L, 1_000.0)) // only two places
        p.heard("tag-1", t0 + 40 * 60_000L, 10.036, 20.000)
        assertEquals(3, p.follower("tag-1", t0 + 40 * 60_000L, 10 * 60_000L, 1_000.0))
        assertEquals(0, p.follower("tag-1", t0 + 41 * 60_000L, 10 * 60_000L, 1_000.0)) // once per two hours

        // A camera by the road, passed going and coming back: the same place each time.
        val q = PlaceFollow()
        q.heard("cam", t0, 10.000, 20.000); q.heard("cam", t0 + 30 * 60_000L, 10.0005, 20.0005); q.heard("cam", t0 + 60 * 60_000L, 10.000, 20.0003)
        assertEquals(0, q.follower("cam", t0 + 60 * 60_000L, 10 * 60_000L, 1_000.0))

        // Three places but all within a few minutes: shorter than the follow time.
        val r = PlaceFollow()
        r.heard("x", t0, 10.000, 20.000); r.heard("x", t0 + 61_000L, 10.018, 20.000); r.heard("x", t0 + 122_000L, 10.036, 20.000)
        assertEquals(0, r.follower("x", t0 + 122_000L, 10 * 60_000L, 1_000.0))
    }

    @Test
    fun `bubble colour follows the threat level`() {
        assertEquals(Bubble.Level.CLEAR, Bubble.level(Threat(true, 30, 0, 0, null)))
        assertEquals(Bubble.Level.FLAGGED, Bubble.level(Threat(true, 30, 2, 0, null)))
        assertEquals(Bubble.Level.ALERT, Bubble.level(Threat(true, 30, 2, 1, "Police equipment")))
    }

    @Test
    fun `camera pre-download - DeFlock files for a radius, read one camera at a time`() {
        val index = CameraBulk.parseIndex(
            """{"regions":["20/-100","40/-100","20/-80","-20/40"],"tile_url":"https://example.invalid/regions/{lat}/{lon}.json?v=1","tile_size_degrees":20}""",
        )
        // A made-up point near 30N 90W with 200 km: inside the 20/-100 file (20-40N, 100-80W) only.
        assertEquals(listOf("20/-100"), CameraBulk.tilesFor(index, CameraBulk.box(30.0, -90.0, 200_000.0)))
        // Near 40N 80W it touches four files' corners; only the ones that exist are asked for.
        assertEquals(setOf("20/-100", "40/-100", "20/-80"), CameraBulk.tilesFor(index, CameraBulk.box(40.0, -80.0, 50_000.0)).toSet())
        assertEquals("https://example.invalid/regions/20/-100.json?v=1", CameraBulk.tileUrl(index, "20/-100"))

        // Objects one at a time, with braces and escaped quotes inside strings.
        val file = """[{"id":1,"lat":10.0,"lon":20.0,"tags":{"surveillance:type":"ALPR","operator":"Made-up {PD} \"North\"","camera:direction":"90"}},
            {"id":2,"lat":10.1,"lon":20.1,"tags":{"manufacturer":"Flock Safety"}}]"""
        val seen = ArrayList<String>()
        CameraBulk.eachObject(java.io.StringReader(file)) { seen += it }
        assertEquals(2, seen.size)
        val cam = CameraBulk.parseCamera(seen[0])!!
        assertEquals(1L, cam.id); assertEquals(CameraKind.PLATE_READER, cam.kind)
        assertEquals("Made-up {PD} \"North\"", cam.operator)
        assertEquals(90f, cam.views.first().bearing, 0.1f)
        assertEquals(CameraKind.PLATE_READER, CameraBulk.parseCamera(seen[1])!!.kind) // every DeFlock entry is a plate reader
    }

    @Test
    fun `map filter hides plate readers or speed cameras separately`() {
        val plate = Camera(1, 10.0, 20.0, emptyList(), "Flock Safety", null, CameraKind.PLATE_READER)
        val speed = Camera(2, 10.0, 20.0, emptyList(), null, null, CameraKind.SPEED)
        val red = Camera(3, 10.0, 20.0, emptyList(), null, null, CameraKind.RED_LIGHT)
        val all = listOf(plate, speed, red)
        assertEquals(all, MapFilter.cameras(all, emptySet()))
        assertEquals(listOf(speed, red), MapFilter.cameras(all, setOf(MapFilter.Item.PLATE)))
        assertEquals(listOf(plate), MapFilter.cameras(all, setOf(MapFilter.Item.SPEED)))
        assertEquals(emptyList<Camera>(), MapFilter.cameras(all, setOf(MapFilter.Item.PLATE, MapFilter.Item.SPEED)))
    }

    @Test
    fun `bluetooth scans at full speed when charging, driving or on screen`() {
        assertFalse(AutoTune.fullSpeedBle(autoOptimize = true, charging = false, driving = false, onScreen = false)) // walking, pocket
        assertTrue(AutoTune.fullSpeedBle(autoOptimize = true, charging = false, driving = true, onScreen = false))
        assertTrue(AutoTune.fullSpeedBle(autoOptimize = true, charging = false, driving = false, onScreen = true))
        assertTrue(AutoTune.fullSpeedBle(autoOptimize = true, charging = true, driving = false, onScreen = false))
        assertTrue(AutoTune.fullSpeedBle(autoOptimize = false, charging = false, driving = false, onScreen = false)) // auto-optimize off: always full
    }

    @Test
    fun `blue dots - sections changed since the baseline until opened, none on a fresh install`() {
        val since = mapOf("ALERTS" to 121, "CAR" to 118, "STORAGE" to 123)
        // Updated from 1.1.9 (111): all three are new.
        assertEquals(setOf("ALERTS", "CAR", "STORAGE"), NewDots.compute(since, 111) { 0 })
        // Opened Alerts in 1.1.24 (126): no dot until something newer lands there.
        assertEquals(setOf("CAR", "STORAGE"), NewDots.compute(since, 111) { if (it == "ALERTS") 126 else 0 })
        // A fresh install of 1.1.25 (127): nothing is "new".
        assertEquals(emptySet<String>(), NewDots.compute(since, 127) { 0 })
        // Coming from 1.1.20 (122): only what changed after it.
        assertEquals(setOf("STORAGE"), NewDots.compute(since, 122) { 0 })
    }

    @Test
    fun `crime hotspots - feed list, both point formats, when they warn`() {
        val feeds = PoliceData.parseRegistry(java.io.File("src/main/assets/crime_feeds.json").readText())
        assertEquals(9, feeds.size)
        assertTrue(feeds.all { it.kind == "crime" && it.trigger in setOf("parked", "night") })
        assertEquals("time1", feeds.first { it.id == "dallas-car-thefts" }.hourField)

        assertEquals(29.9 to -90.1, PoliceData.pointOf(org.json.JSONObject("""{"type":"Point","coordinates":[-90.1,29.9]}""")))
        assertEquals(32.8 to -96.8, PoliceData.pointOf(org.json.JSONObject("""{"latitude":"32.8","longitude":"-96.8","human_address":"{}"}""")))
        assertEquals(null, PoliceData.pointOf(org.json.JSONObject("""{"latitude":"0","longitude":"0"}""")))

        val breakins = PoliceData.Hotspot("x-car-breakins", 10.0, 20.0, 12, "8-10 PM", "in the last 90 days", "car break-ins", "crime", "parked")
        val robberies = PoliceData.Hotspot("x-robberies", 10.0, 20.0, 5, null, "in the last 90 days", "robberies", "crime", "night")
        val stops = PoliceData.Hotspot("x", 10.0, 20.0, 40, null, "in the last 90 days", "traffic stops")
        val all = listOf(breakins, robberies, stops)
        // Driving past: nothing. Parked a minute: the break-ins. At night on foot: the robberies.
        assertEquals(null, PoliceData.crimeAlert(all, 10.0, 20.0, parked = false, slow = false, hour = 14))
        assertEquals(breakins, PoliceData.crimeAlert(all, 10.0005, 20.0, parked = true, slow = true, hour = 14)?.first)
        assertEquals(robberies, PoliceData.crimeAlert(listOf(robberies), 10.0, 20.0, parked = false, slow = true, hour = 22)?.first)
        assertEquals(null, PoliceData.crimeAlert(listOf(robberies), 10.0, 20.0, parked = false, slow = true, hour = 13)) // daytime
        assertEquals(null, PoliceData.crimeAlert(all, 10.01, 20.0, parked = true, slow = true, hour = 14)) // a kilometre away
        assertEquals(null, PoliceData.crimeAlert(listOf(breakins.copy(count = 6)), 10.0, 20.0, parked = true, slow = true, hour = 14)) // too few
    }
}
