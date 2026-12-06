package app.sirenscout

import android.content.Context
import kotlin.math.roundToLong

class Prefs(context: Context) {
    companion object {
        const val FILE = "settings"
        const val MIN_BAND_THRESHOLD_DB = 12f
    }
    private val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Matches weaker than this (dBm) are listed but don't alert. */
    var rssiThreshold: Int
        get() = sp.getInt("rssi_threshold", -90)
        set(v) = sp.edit().putInt("rssi_threshold", v).apply()

    /** Listen for cars' tire-pressure sensors (315 MHz) with the SDR, to spot a car following you. */
    var tireSensors: Boolean
        get() = sp.getBoolean("tire_sensors", true)
        set(v) = sp.edit().putBoolean("tire_sensors", v).apply()

    /** Tire sensors heard at the start of scanning sessions: "id:sessions", for learning your own car. */
    var tireStarts: Map<String, Int>
        get() = sp.getStringSet("tire_starts", emptySet())!!.mapNotNull { e -> e.split(':').takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: 0) } }.toMap()
        set(v) = sp.edit().putStringSet("tire_starts", v.entries.sortedByDescending { it.value }.take(64).map { "${it.key}:${it.value}" }.toSet()).apply()

    var rfEnabled: Boolean
        get() = sp.getBoolean("rf_enabled", false)
        set(v) = sp.edit().putBoolean("rf_enabled", v).apply()

    var rtlHost: String
        get() = sp.getString("rtl_host", "127.0.0.1") ?: "127.0.0.1"
        set(v) = sp.edit().putString("rtl_host", v).apply()

    var rtlPort: Int
        get() = sp.getInt("rtl_port", 1234)
        set(v) = sp.edit().putInt("rtl_port", v).apply()

    /** Frequencies in MHz, separated by commas or whitespace. */
    var rfFrequencies: String
        get() = sp.getString("rf_frequencies", "") ?: ""
        set(v) = sp.edit().putString("rf_frequencies", v).apply()

    /** How far above the learned noise floor (dB) a channel must rise to count as a transmission. */
    var rfThresholdDb: Float
        get() = sp.getFloat("rf_threshold_db", 10f)
        set(v) = sp.edit().putFloat("rf_threshold_db", v).apply()

    /** Tuner gain in tenths of a dB, as rtl_tcp expects. */
    var rfGainTenthsDb: Int
        get() = sp.getInt("rf_gain", 297)
        set(v) = sp.edit().putInt("rf_gain", v).apply()

    /** Alert when police equipment keeps traveling with you. */
    var followAlerts: Boolean
        get() = sp.getBoolean("follow_alerts", true)
        set(v) = sp.edit().putBoolean("follow_alerts", v).apply()

    var followMinutes: Int
        get() = sp.getInt("follow_minutes", 5)
        set(v) = sp.edit().putInt("follow_minutes", v).apply()

    /** Stored in meters; the UI shows miles or km depending on locale. */
    var followDistanceM: Float
        get() = sp.getFloat("follow_distance_m", 1609f)
        set(v) = sp.edit().putFloat("follow_distance_m", v).apply()

    /** Show plate readers mapped in OpenStreetMap and alert when approaching one. */
    /**
     * Mapped plate readers from OpenStreetMap. Downloads from the internet, so it's opt-in in the
     * public edition (which has a REPO_URL) and on by default in the maintainer's own builds.
     */
    var knownCameras: Boolean
        get() = sp.getBoolean("known_cameras", BuildConfig.REPO_URL.isEmpty())
        set(v) = sp.edit().putBoolean("known_cameras", v).apply()

    /** Also show and alert for speed and red-light cameras (part of the same download). */
    var speedCameras: Boolean
        get() = sp.getBoolean("speed_cameras", true)
        set(v) = sp.edit().putBoolean("speed_cameras", v).apply()

    /** Vehicle routers alert on their own (off: only with a vehicle model name or other police gear nearby). */
    var routersAlone: Boolean
        get() = sp.getBoolean("routers_alone", false)
        set(v) = sp.edit().putBoolean("routers_alone", v).apply()

    /** First-time setup was finished or skipped. */
    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) = sp.edit().putBoolean("setup_done", v).apply()

    /** The one-time "take the tour" card was answered. */
    var tourOffered: Boolean
        get() = sp.getBoolean("tour_offered", false)
        set(v) = sp.edit().putBoolean("tour_offered", v).apply()

    /** Upright with the map open: how much of the space below the tabs the map takes (the list gets the rest). */
    var mapSplit: Float
        get() = sp.getFloat("map_split", 0.55f)
        set(v) = sp.edit().putFloat("map_split", v).apply()

    /** In the map + list view, tapping a device shows it on the map (true) or opens its details. */
    var splitTapShowsOnMap: Boolean
        get() = sp.getBoolean("split_tap_map", true)
        set(v) = sp.edit().putBoolean("split_tap_map", v).apply()

    /** Keep the route of each scanning session (on the phone only) to look at again on the map. */
    var recordDrives: Boolean
        get() = sp.getBoolean("record_drives", true)
        set(v) = sp.edit().putBoolean("record_drives", v).apply()

    /** "vector" (sharp text, MapLibre + OpenFreeMap) or "osm" (classic OpenStreetMap tiles). */
    var mapStyle: String
        get() = sp.getString("map_style", "osm") ?: "osm"
        set(v) = sp.edit().putString("map_style", v).apply()

    /** Set while the vector map starts; still set at the next launch means it crashed starting. */
    var vectorStarting: Boolean
        get() = sp.getBoolean("vector_starting", false)
        set(v) = sp.edit().putBoolean("vector_starting", v).commit().let { }

    /** History heatmap on the map: how far back, in days (0 = off, -1 = everything). */
    var heatmapDays: Int
        get() = sp.getInt("heatmap_days", 0)
        set(v) = sp.edit().putInt("heatmap_days", v).apply()

    /** Map turns so the direction of travel points up while following (off: always north up). */
    var mapHeadingUp: Boolean
        get() = sp.getBoolean("map_heading_up", true)
        set(v) = sp.edit().putBoolean("map_heading_up", v).apply()

    /** How much bigger to draw map tiles, and so their street names (1 = normal size for the screen). */
    var mapTextScale: Float
        get() = sp.getFloat("map_text_scale", 1f)
        set(v) = sp.edit().putFloat("map_text_scale", v).apply()

    /**
     * Police call data from cities' open data (traffic-stop hotspots, live calls). Downloads from
     * the internet, so opt-in in the public edition, on in the maintainer's builds.
     */
    var policeData: Boolean
        get() = sp.getBoolean("police_data", BuildConfig.REPO_URL.isEmpty())
        set(v) = sp.edit().putBoolean("police_data", v).apply()
    /** Crime hotspots (car break-ins, car thefts, robberies): off until turned on. */
    var crimeAlerts: Boolean
        get() = sp.getBoolean("crime_alerts", false)
        set(v) = sp.edit().putBoolean("crime_alerts", v).apply()

    var hotspotAlerts: Boolean
        get() = sp.getBoolean("hotspot_alerts", true)
        set(v) = sp.edit().putBoolean("hotspot_alerts", v).apply()
    /** Alerts for crash hotspots: off by default, since busy roads have many. */
    var crashAlerts: Boolean
        get() = sp.getBoolean("crash_alerts", false)
        set(v) = sp.edit().putBoolean("crash_alerts", v).apply()
    var liveCalls: Boolean
        get() = sp.getBoolean("live_calls", true)
        set(v) = sp.edit().putBoolean("live_calls", v).apply()

    /** Most the saved map pictures may take up, in MB (Settings > Data, AI & help). */
    var mapCacheMb: Int
        get() = sp.getInt("map_cache_mb", MapCache.DEFAULT_MB)
        set(v) = sp.edit().putInt("map_cache_mb", v).apply()

    /** The name other searchers see in Search together. */
    var searchName: String
        // The phone's model ("Pixel 10 Pro") unless you typed a name; the first build's default
        // ("Searcher" + the model's last 4 letters) counts as untyped.
        get() = sp.getString("search_name", null)?.takeIf { it != "Searcher ${android.os.Build.MODEL.takeLast(4)}" }
            ?: android.os.Build.MODEL.take(24)
        set(v) = sp.edit().putString("search_name", v.trim().take(24)).apply()

    /** The MeshCore companion radio Search together uses ("" = none): Bluetooth address and name. */
    var meshcoreRadio: String
        get() = sp.getString("meshcore_radio", "") ?: ""
        set(v) = sp.edit().putString("meshcore_radio", v).apply()
    /**
     * The mesh radios Search together uses (Bluetooth addresses; MeshCore or Meshtastic, told
     * apart when a search starts). Older versions kept one of each kind; those carry over.
     */
    var meshRadios: Set<String>
        get() = sp.getStringSet("mesh_radios", null)?.toSet()
            ?: setOf(meshcoreRadio, meshtasticRadio).filter { it.isNotEmpty() }.toSet()
        set(v) = sp.edit().putStringSet("mesh_radios", v).apply()

    /** The Meshtastic radio Search together uses ("" = none). */
    var meshtasticRadio: String
        get() = sp.getString("meshtastic_radio", "") ?: ""
        set(v) = sp.edit().putString("meshtastic_radio", v).apply()
    var meshcoreRadioName: String
        get() = sp.getString("meshcore_radio_name", "") ?: ""
        set(v) = sp.edit().putString("meshcore_radio_name", v).apply()

    var cameraAlertM: Float
        get() = sp.getFloat("camera_alert_m", 250f)
        set(v) = sp.edit().putFloat("camera_alert_m", v).apply()

    // Turn on what scanning needs, asking via Android's own prompts. All on by default.
    var autoBluetooth: Boolean
        get() = sp.getBoolean("auto_bluetooth", true)
        set(v) = sp.edit().putBoolean("auto_bluetooth", v).apply()

    var autoLocation: Boolean
        get() = sp.getBoolean("auto_location", true)
        set(v) = sp.edit().putBoolean("auto_location", v).apply()

    var autoWifi: Boolean
        get() = sp.getBoolean("auto_wifi", true)
        set(v) = sp.edit().putBoolean("auto_wifi", v).apply()

    var autoBattery: Boolean
        get() = sp.getBoolean("auto_battery", true)
        set(v) = sp.edit().putBoolean("auto_battery", v).apply()

    /** Alert when an item tracker (AirTag, Tile…) that isn't yours travels with you. */
    var trackerAlerts: Boolean
        get() = sp.getBoolean("tracker_alerts", true)
        set(v) = sp.edit().putBoolean("tracker_alerts", v).apply()

    var trackerMinutes: Int
        get() = sp.getInt("tracker_minutes", 10)
        set(v) = sp.edit().putInt("tracker_minutes", v).apply()

    /** Choose scanning settings from the phone's state (charging, SDR plugged in, speed). */
    var autoOptimize: Boolean
        get() = sp.getBoolean("auto_optimize", true)
        set(v) = sp.edit().putBoolean("auto_optimize", v).apply()

    /** Scan Wi-Fi every 8 s when Android's scan throttling is off; otherwise every 31 s. */
    var fastWifi: Boolean
        get() = sp.getBoolean("fast_wifi", true)
        set(v) = sp.edit().putBoolean("fast_wifi", v).apply()

    /** With the screen off, keep a filtered BLE scan for the identifiers Android can filter on. */
    var screenOffScan: Boolean
        get() = sp.getBoolean("screen_off_scan", true)
        set(v) = sp.edit().putBoolean("screen_off_scan", v).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean("keep_screen_on", true)
        set(v) = sp.edit().putBoolean("keep_screen_on", v).apply()

    /** Where the laptop publishes updates (over Tailscale). Blank turns update checks off. */
    var updateUrl: String
        get() = sp.getString("update_url", DEFAULT_UPDATE_URL) ?: DEFAULT_UPDATE_URL
        set(v) = sp.edit().putString("update_url", v.trim()).apply()

    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0L)
        set(v) = sp.edit().putLong("last_update_check", v).apply()

    /** Band watch: sweep the bands radios transmit on, for nearby transmitters anywhere. */
    var band700: Boolean
        get() = sp.getBoolean("band_700", true)
        set(v) = sp.edit().putBoolean("band_700", v).apply()

    var bandNpspac: Boolean
        get() = sp.getBoolean("band_npspac", true)
        set(v) = sp.edit().putBoolean("band_npspac", v).apply()

    var band800Shared: Boolean
        get() = sp.getBoolean("band_800_shared", false)
        set(v) = sp.edit().putBoolean("band_800_shared", v).apply()

    /** How far above a channel's usual level counts as "nearby"; higher = closer transmitters only. */
    var bandThresholdDb: Float
        // Never below 12 dB: lower, ordinary noise sets off radio alerts (it doesn't help tire sensors).
        get() = sp.getFloat("band_threshold_db", 15f).coerceAtLeast(MIN_BAND_THRESHOLD_DB)
        set(v) = sp.edit().putFloat("band_threshold_db", v).apply()

    /** Traffic-stop hotspot alerts only at times of day when stops there are common. */
    var hotspotTimeOfDay: Boolean
        get() = sp.getBoolean("hotspot_time_of_day", true)
        set(v) = sp.edit().putBoolean("hotspot_time_of_day", v).apply()

    /** LTE Band 14 uplink (FirstNet). Off by default: it adds time to each sweep and is only a weak sign. */
    var bandFirstNet: Boolean
        get() = sp.getBoolean("band_firstnet", false)
        set(v) = sp.edit().putBoolean("band_firstnet", v).apply()

    fun bands(): List<RadioBand> = buildList {
        if (band700) add(Bands.PS_700)
        if (bandNpspac) add(Bands.NPSPAC)
        if (band800Shared) add(Bands.SHARED_800)
        if (bandFirstNet) add(Bands.FIRSTNET)
    }

    /** Ranges never to report, one per line: "462-469 business band" (MHz). */
    var rfExcluded: String
        get() = sp.getString("rf_excluded", "") ?: ""
        set(v) = sp.edit().putString("rf_excluded", v).apply()

    fun excludedRanges(): List<LongRange> = RfText.ranges(rfExcluded)

    /** Names for watched frequencies: "154.4300 County fire" lines. */
    fun frequencyNames(): Map<Long, String> = RfText.names(rfFrequencies)

    /** Serve a live page for another screen on the local network (e.g. a car's browser). */
    var carDisplay: Boolean
        get() = sp.getBoolean("car_display", false)
        set(v) = sp.edit().putBoolean("car_display", v).apply()

    // Drones and police aircraft (AirWatch).
    /** Drones' Remote ID broadcasts, heard directly. */
    /** Also listen for drone Remote ID over Wi-Fi Aware (off until turned on). */
    var airNan: Boolean
        get() = sp.getBoolean("air_nan", false)
        set(v) = sp.edit().putBoolean("air_nan", v).apply()

    var airDrones: Boolean
        get() = sp.getBoolean("air_drones", true)
        set(v) = sp.edit().putBoolean("air_drones", v).apply()
    /**
     * Law-enforcement aircraft from the online ADS-B feed (adsb.lol). On by default in the
     * maintainer's own builds (Siren, Siren Test); opt-in in the public edition, which links to its
     * project page (REPO_URL), since it fetches from the internet.
     */
    /**
     * Where police aircraft come from: "online" (the adsb.lol feed), "dongle" (the phone's own radio
     * dongle on 1090 MHz, no internet) or "auto" (online, and the dongle whenever the feed can't be reached).
     */
    var airSource: String
        get() = sp.getString("air_source", "auto") ?: "auto"
        set(v) = sp.edit().putString("air_source", v).apply()

    var airAircraft: Boolean
        get() = sp.getBoolean("air_aircraft", BuildConfig.REPO_URL.isEmpty())
        set(v) = sp.edit().putBoolean("air_aircraft", v).apply()
    /** Also list every other aircraft (no alerts), e.g. to check the feed is working. */
    /** Ask hexdb.io for aircraft details (online; its data terms aren't clearly open, so opt-in in the public edition). */
    var hexdbLookups: Boolean
        get() = sp.getBoolean("hexdb_lookups", !BuildConfig.PUBLIC_EDITION)
        set(v) = sp.edit().putBoolean("hexdb_lookups", v).apply()
    var airShowAll: Boolean
        get() = sp.getBoolean("air_show_all", false)
        set(v) = sp.edit().putBoolean("air_show_all", v).apply()
    /** Alert when a police aircraft is within this many miles. */
    var airAlertMiles: Float
        get() = sp.getFloat("air_alert_miles", 5f)
        set(v) = sp.edit().putFloat("air_alert_miles", v).apply()

    /** Also serve the car display on Wi-Fi networks the phone has joined, not just its hotspot / USB. */
    var carOnWifi: Boolean
        get() = sp.getBoolean("car_on_wifi", false)
        set(v) = sp.edit().putBoolean("car_on_wifi", v).apply()

    /** Secret part of the car display address, so other devices on the hotspot can't open it. */
    var carCode: String
        get() = sp.getString("car_code", null) ?: CarDisplay.newCode().also { carCode = it }
        set(v) = sp.edit().putString("car_code", v).apply()

    /** Colour of your own position marker on the map. */
    var locationColor: Int
        get() = sp.getInt("location_color", LocationMarker.COLORS.first().second)
        set(v) = sp.edit().putInt("location_color", v).apply()

    /** All nearby leaves out ordinary consumer devices (routers, phones, headphones…). */
    var hideEveryday: Boolean
        get() = sp.getBoolean("hide_everyday", true)
        set(v) = sp.edit().putBoolean("hide_everyday", v).apply()

    /** Ask the on-device AI about unidentified devices while the app is on screen. */
    /** Off until the user opts in. */
    var aiEnabled: Boolean
        get() = sp.getBoolean("ai_enabled", false)
        set(v) = sp.edit().putBoolean("ai_enabled", v).apply()

    /** Let the on-device AI quiet weak router / fleet matches whose names read like a shop or home (never adds alerts). */
    var aiQuietWeak: Boolean
        get() = sp.getBoolean("ai_quiet_weak", true)
        set(v) = sp.edit().putBoolean("ai_quiet_weak", v).apply()

    /** Warn while driving towards a place with more than one fatal crash (needs the fatal-crash download). */
    var fatalCrashAlerts: Boolean
        get() = sp.getBoolean("fatal_crash_alerts", true)
        set(v) = sp.edit().putBoolean("fatal_crash_alerts", v).apply()

    /** Show the big driving view when the phone is sideways while scanning. */
    var drivingView: Boolean
        get() = sp.getBoolean("driving_view", true)
        set(v) = sp.edit().putBoolean("driving_view", v).apply()

    /** Settings > Appearance. */
    var theme: ThemeChoice
        get() = runCatching { ThemeChoice.valueOf(sp.getString("theme", null) ?: "NAVY") }.getOrDefault(ThemeChoice.NAVY)
        set(v) { sp.edit().putString("theme", v.name).apply(); SirenTheme.changed.value++ }

    /** When scanning stops with Siren on screen, show an AI summary of that scan. */
    var aiSummarizeOnStop: Boolean
        get() = sp.getBoolean("ai_summarize_on_stop", false)
        set(v) = sp.edit().putBoolean("ai_summarize_on_stop", v).apply()

    // Alert sounds, per kind. Police, radio, trackers and plate readers on by default.
    var soundPolice: Boolean
        get() = sp.getBoolean("sound_police", true)
        set(v) = sp.edit().putBoolean("sound_police", v).apply()
    var soundRadio: Boolean
        get() = sp.getBoolean("sound_radio", true)
        set(v) = sp.edit().putBoolean("sound_radio", v).apply()
    var soundTracker: Boolean
        get() = sp.getBoolean("sound_tracker", true)
        set(v) = sp.edit().putBoolean("sound_tracker", v).apply()
    var soundCamera: Boolean
        get() = sp.getBoolean("sound_camera", true)
        set(v) = sp.edit().putBoolean("sound_camera", v).apply()
    var soundSpeedCamera: Boolean
        get() = sp.getBoolean("sound_speed_camera", true)
        set(v) = sp.edit().putBoolean("sound_speed_camera", v).apply()
    var soundAir: Boolean
        get() = sp.getBoolean("sound_air", true)
        set(v) = sp.edit().putBoolean("sound_air", v).apply()
    var soundOther: Boolean
        get() = sp.getBoolean("sound_other", false)
        set(v) = sp.edit().putBoolean("sound_other", v).apply()
    // Syncing with the user's other phones (PhoneSync).
    /** Let other phones sync with this one. */
    var syncServe: Boolean
        get() = sp.getBoolean("sync_serve", false)
        set(v) = sp.edit().putBoolean("sync_serve", v).apply()
    /** This phone's code, which the other phone enters. */
    val syncCode: String
        get() = sp.getString("sync_code", null) ?: PhoneSync.newCode().also { newSyncCode(it) }
    fun newSyncCode(code: String = PhoneSync.newCode()) = sp.edit().putString("sync_code", code).apply()
    /** The other phone's Tailscale address, and its code. Blank: don't sync with another phone. */
    var syncPartner: String
        get() = sp.getString("sync_partner", "") ?: ""
        set(v) = sp.edit().putString("sync_partner", v).apply()
    var syncPartnerCode: String
        get() = sp.getString("sync_partner_code", "") ?: ""
        set(v) = sp.edit().putString("sync_partner_code", v).apply()
    /** Also sync history, which includes where things were seen. */
    var syncHistory: Boolean
        get() = sp.getBoolean("sync_history", false)
        set(v) = sp.edit().putBoolean("sync_history", v).apply()

    /** Off: sounds always come out of the phone's own speaker, even when the car is connected. */
    var soundThroughCar: Boolean
        get() = sp.getBoolean("sound_through_car", false)
        set(v) = sp.edit().putBoolean("sound_through_car", v).apply()
    /** Play on the alarm volume, so sounds are heard even with the phone on silent. */
    /** Keep the screen on while Siren is open on a charger, so every signal is heard (Android filters screen-off scans). */
    var screenOnCharging: Boolean
        get() = sp.getBoolean("screen_on_charging", false)
        set(v) = sp.edit().putBoolean("screen_on_charging", v).apply()

    /** The finder's feedback: 0 beeps, 1 vibration, 2 both. */
    var finderFeedback: Int
        get() = sp.getInt("finder_feedback", 0)
        set(v) = sp.edit().putInt("finder_feedback", v).apply()

    /** Say alerts out loud through text-to-speech (only those whose Sound switch is on). */
    var speakAlerts: Boolean
        get() = sp.getBoolean("speak_alerts", false)
        set(v) = sp.edit().putBoolean("speak_alerts", v).apply()

    var soundWhenSilent: Boolean
        get() = sp.getBoolean("sound_when_silent", false)
        set(v) = sp.edit().putBoolean("sound_when_silent", v).apply()

    val isLocalSdr get() = rtlHost == "127.0.0.1" || rtlHost.equals("localhost", ignoreCase = true)

    fun frequenciesHz(): List<Long> = RfText.frequencies(rfFrequencies)
}

/** What scanning has found out about Wi-Fi scan throttling, for phones that hide the setting. */
object WifiThrottle {
    /** True once 5 fast scans in a row went through; false after a fast scan was refused. */
    @Volatile var detectedOff = false
}

/**
 * True when "Wi-Fi scan throttling" is switched off in Developer options. The setting isn't
 * public API, and Android 12+ hides it from most apps, so anything unexpected counts as throttled;
 * the scanner then finds out by trying (see [WifiThrottle]).
 */
fun wifiThrottlingOff(context: Context): Boolean = runCatching {
    android.provider.Settings.Global.getInt(context.contentResolver, "wifi_scan_throttle_enabled", 1) == 0
}.getOrDefault(false)

/** Where this build updates itself from (set in local.properties); blank when it doesn't. */
const val DEFAULT_UPDATE_URL = BuildConfig.UPDATE_URL

/** The same server by IP, for phones whose DNS can't see Tailscale names. */
const val FALLBACK_UPDATE_URL = BuildConfig.UPDATE_FALLBACK_URL

/** False for builds that are updated by an app store (F-Droid) rather than by Siren itself. */
const val SELF_UPDATES = DEFAULT_UPDATE_URL != ""

/**
 * The radio settings' text fields (pure, for testing). Watched frequencies: numbers in MHz,
 * separated by commas or spaces, or one per line with a name ("154.4300 County fire").
 * Excluded ranges: "462-469 business band", one per line. (Formats after RF Sentinel's.)
 */
object RfText {
    private const val MIN_MHZ = 24.0
    private const val MAX_MHZ = 1766.0 // typical RTL-SDR tuning range
    private val NAMED = Regex("""^\s*(\d{2,4}(?:[.,]\d+)?)\s*(?:mhz)?\s+([^\d\s].*)$""", RegexOption.IGNORE_CASE)
    private val RANGE = Regex("""^\s*(\d{2,4}(?:\.\d+)?)\s*(?:-|–|to)\s*(\d{2,4}(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

    private fun hz(mhz: Double) = (mhz * 1e6).roundToLong()

    fun frequencies(text: String): List<Long> = text.lines().flatMap { line ->
        NAMED.find(line)?.let { listOf(it.groupValues[1].replace(',', '.')) } ?: line.split(Regex("[,\\s]+"))
    }.mapNotNull { it.toDoubleOrNull() }.filter { it in MIN_MHZ..MAX_MHZ }.map(::hz).distinct()

    fun names(text: String): Map<Long, String> = text.lines().mapNotNull { line ->
        val m = NAMED.find(line) ?: return@mapNotNull null
        val mhz = m.groupValues[1].replace(',', '.').toDoubleOrNull()?.takeIf { it in MIN_MHZ..MAX_MHZ } ?: return@mapNotNull null
        hz(mhz) to m.groupValues[2].trim()
    }.toMap()

    fun ranges(text: String): List<LongRange> = text.lines().mapNotNull { line ->
        val m = RANGE.find(line) ?: return@mapNotNull null
        val a = m.groupValues[1].toDouble(); val b = m.groupValues[2].toDouble()
        hz(minOf(a, b))..hz(maxOf(a, b))
    }
}
