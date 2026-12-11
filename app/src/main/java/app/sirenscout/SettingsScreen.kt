package app.sirenscout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private enum class SettingsPage(val title: String, val summary: String) {
    APPEARANCE("Appearance", "Themes: Navy, Midnight, Daylight, high contrast, auto day / night"),
    ALERTS("Alerts", "Sounds, signal strength, police following you, unknown trackers"),
    CAMERAS("Cameras", "Plate readers, speed and red-light cameras on the map and alert distance"),
    POLICE("Police call data", "Traffic-stop hotspots and live police calls from cities' open data, US fatal crashes"),
    AIR("Drones & aircraft", "Drones' Remote ID, police helicopters and planes"),
    SCANNING("Scanning", "Start when your car connects, auto-optimize, Wi-Fi, screen off, turning things on"),
    MAP("Map", "Your location marker, map text size"),
    TOGETHER("Search together", "Your name and mesh radio for searching with other people"),
    STORAGE("Storage", "How much map and downloaded data Siren keeps on the phone"),
    RADIO("Radio (RF dongle)", "Band watch, frequencies, receiver"),
    RULES("Watch rules & hidden", "Your own signatures, hidden devices, muted trackers"),
    CAR("Car display", "Show Siren in your car's browser"),
    DATA("Backup, sharing & updates", "Back up and restore, share data or the app, updates"),
    AI("On-device AI", "Optional Gemini Nano guesses for devices Siren can't identify (off until you turn it on)"),
    HELP("Help & diagnostics", "User manual, what's new, scan health, logs and crash reports"),
}

/** The menu: a few groups, each showing one or more sections on its page. */
private enum class SettingsGroup(val title: String, val summary: String, val icon: () -> androidx.compose.ui.graphics.vector.ImageVector, val pages: List<SettingsPage>) {
    APPEARANCE("Appearance", "Themes, day / night", { UiIcons.palette }, listOf(SettingsPage.APPEARANCE)),
    ALERTS("Alerts", "Sounds, voice, what notifies you", { UiIcons.bell }, listOf(SettingsPage.ALERTS)),
    SCANNING("Scanning & car", "Start with your car, car display, battery", { UiIcons.car }, listOf(SettingsPage.SCANNING, SettingsPage.CAR)),
    MAP("Map & cameras", "Plate readers, speed cameras, map", { UiIcons.map }, listOf(SettingsPage.CAMERAS, SettingsPage.MAP)),
    POLICE("Police & crash data", "City feeds, crime spots, US fatal crashes", { UiIcons.shield }, listOf(SettingsPage.POLICE)),
    AIR("Aircraft, drones & radio", "Police aircraft, Remote ID, RF dongle", { UiIcons.air }, listOf(SettingsPage.AIR, SettingsPage.RADIO)),
    TOGETHER("Search together", "Your name, mesh radio, searching as a group", { UiIcons.people }, listOf(SettingsPage.TOGETHER)),
    RULES("Watch rules & hidden", "Your own rules, hidden and muted devices", { UiIcons.hidden }, listOf(SettingsPage.RULES)),
    DATA("Data, AI & help", "Storage, backup, on-device AI, manual", { UiIcons.list }, listOf(SettingsPage.STORAGE, SettingsPage.DATA, SettingsPage.AI, SettingsPage.HELP));

    fun visiblePages() = pages.filter { it != SettingsPage.AI || AiEngine.AVAILABLE_IN_BUILD }
}

@Composable
private fun SettingsGroupRow(g: SettingsGroup, isNew: Boolean, onOpen: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .then(SirenTheme.colors.panelBorder?.let { Modifier.border(1.dp, it, shape) } ?: Modifier)
            .clickable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(g.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(g.title, style = MaterialTheme.typography.titleMedium)
            Text(g.summary, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (isNew) NewDot()
        androidx.compose.material3.Icon(UiIcons.chevronRight, contentDescription = null, tint = Muted)
    }
}

/** Settings as a menu of sections, each opening its own page, instead of one long list. */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    var group by rememberSaveable { mutableStateOf<SettingsGroup?>(null) }
    var showManual by remember { mutableStateOf(false) }
    if (showManual) ManualDialog(onClose = { showManual = false })
    var showNotes by remember { mutableStateOf(false) }
    if (showNotes) ReleaseNotesDialog(onClose = { showNotes = false })

    FullScreenPage(onDismiss = onClose) {
        // Back goes from a section to the menu, and from the menu out of Settings.
        BackHandler { if (group != null) group = null else onClose() }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.padding(start = 4.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (group != null) androidx.compose.material3.IconButton(onClick = { group = null }) {
                        androidx.compose.material3.Icon(UiIcons.back, contentDescription = "Back")
                    }
                    Text(
                        group?.title ?: "Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f).padding(start = if (group == null) 12.dp else 0.dp),
                    )
                    TextButton(onClick = onClose) { Text("Done") }
                }
                HorizontalDivider()
                // The menu keeps its own place; each section opens at the top. (One shared scroll
                // position left the menu scrolled down after backing out of a long section.)
                val menuScroll = rememberScrollState()
                val pageScroll = remember(group) { androidx.compose.foundation.ScrollState(0) }
                Column(
                    Modifier.verticalScroll(if (group == null) menuScroll else pageScroll).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val dotContext = LocalContext.current
                    remember { NewDots.load(dotContext) }
                    val newHere by NewDots.unseen.collectAsStateWithLifecycle()
                    val g = group
                    if (g == null) SettingsGroup.entries.forEach { grp ->
                        val pages = grp.visiblePages()
                        if (pages.isEmpty()) return@forEach
                        SettingsGroupRow(grp, pages.any { it.name in newHere }) {
                            pages.forEach { NewDots.opened(dotContext, it.name) }
                            group = grp
                        }
                    } else {
                        val pages = g.visiblePages()
                        pages.forEachIndexed { i, p ->
                            if (pages.size > 1) {
                                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                                Text(p.title, style = MaterialTheme.typography.titleLarge)
                            }
                            SettingsBody(p, onClose, onManual = { showManual = true }, onNotes = { showNotes = true })
                        }
                    }
                }
            }
        }
    }
}

/** One section's settings (several sections can share a page; see SettingsGroup). */
@Composable
private fun SettingsBody(page: SettingsPage, onClose: () -> Unit, onManual: () -> Unit, onNotes: () -> Unit) {
    when (page) {
                        SettingsPage.APPEARANCE -> AppearanceSettings()
                        SettingsPage.ALERTS -> AlertSettings()
                        SettingsPage.CAMERAS -> CameraSettings()
                        SettingsPage.POLICE -> {
                            PoliceDataSettings()
                            HorizontalDivider()
                            FatalCrashSettings()
                        }
                        SettingsPage.AIR -> AirSettings()
                        SettingsPage.SCANNING -> {
                            val prefs = Prefs(LocalContext.current)
                            var auto by remember { mutableStateOf(prefs.autoOptimize) }
                            AutoOffWarning()
                            CarStartSettings()
                            HorizontalDivider()
                            var screenOn by remember { mutableStateOf(prefs.screenOnCharging) }
                            SettingRow(
                                "Keep the screen on while charging",
                                "With Siren open on a charger (in the car, say) the screen stays on, so Siren hears everything: with the screen off, " +
                                    "Android only passes on a few kinds of Bluetooth signal, and some police gear (WatchGuard, Digital Ally and other " +
                                    "body and in-car cameras) can't be heard. Bluetooth also scans at full speed while driving.",
                                screenOn,
                            ) { screenOn = it; prefs.screenOnCharging = it }
                            ScanningSettings(prefs, auto) { auto = it; prefs.autoOptimize = it }
                            AutoEnableSettings(prefs)
                        }
                        SettingsPage.MAP -> {
                            LocationColorSetting()
                            HorizontalDivider()
                            MapTextSetting()
                        }
                        SettingsPage.STORAGE -> StorageSettings()
                        SettingsPage.TOGETHER -> SearchTogetherSettings()
                        SettingsPage.RADIO -> RadioSettings()
                        SettingsPage.RULES -> {
                            WatchRuleList()
                            HorizontalDivider()
                            HiddenList()
                        }
                        SettingsPage.CAR -> CarDisplaySettings(Prefs(LocalContext.current))
                        SettingsPage.DATA -> {
                            val context = LocalContext.current
                            Text("Backup", style = MaterialTheme.typography.titleSmall)
                            BackupButtons()
                            HorizontalDivider()
                            Text("Share data with another phone", style = MaterialTheme.typography.titleSmall)
                            DataShareButtons()
                            HorizontalDivider()
                            Text("Sync automatically", style = MaterialTheme.typography.titleSmall)
                            PhoneSyncSettings()
                            HorizontalDivider()
                            Text("Share Siren", style = MaterialTheme.typography.titleSmall)
                            OutlinedButton(onClick = { AppShare.share(context) }, modifier = Modifier.fillMaxWidth()) { Text("Share Siren") }
                            Text(
                                "Sends this installed copy (${appVersion(context)}) through Android's share menu - Quick Share, Bluetooth, a messaging app. The other phone installs it from the file.",
                                style = MaterialTheme.typography.bodySmall, color = Muted,
                            )
                            if (SELF_UPDATES) {
                                HorizontalDivider()
                                UpdateSettings(Prefs(context))
                            } else if (BuildConfig.REPO_URL.isNotEmpty()) {
                                HorizontalDivider()
                                PublicUpdateSettings()
                            }
                        }
                        SettingsPage.AI -> AiSettings()
                        SettingsPage.HELP -> {
                            OutlinedButton(onClick = { onManual() }, modifier = Modifier.fillMaxWidth()) { Text("User manual") }
                            OutlinedButton(onClick = { onNotes() }, modifier = Modifier.fillMaxWidth()) { Text("What's new") }
                            OutlinedButton(onClick = { onClose(); Onboarding.stage.value = Onboarding.Stage.TOUR }, modifier = Modifier.fillMaxWidth()) { Text("Take the tour") }
                            OutlinedButton(onClick = { onClose(); Onboarding.stage.value = Onboarding.Stage.SETUP }, modifier = Modifier.fillMaxWidth()) { Text("Run setup again") }
                            SuggestButtons()
                            Credits()
                            DiagnosticsButtons()
                        }
                        }
}

@Composable
internal fun SettingRow(title: String, detail: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    // The whole row flips the switch, not just the switch itself.
    Row(Modifier.clickable(enabled = enabled) { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun AlertSettings() {
    val prefs = Prefs(LocalContext.current)
    var rssi by remember { mutableFloatStateOf(prefs.rssiThreshold.toFloat()) }
    var followAlerts by remember { mutableStateOf(prefs.followAlerts) }
    var followMinutes by remember { mutableFloatStateOf(prefs.followMinutes.toFloat()) }
    val unit = if (usesMiles()) 1609.34f else 1000f
    var followDistance by remember { mutableFloatStateOf(prefs.followDistanceM / unit) }
    var trackerAlerts by remember { mutableStateOf(prefs.trackerAlerts) }
    var trackerMinutes by remember { mutableFloatStateOf(prefs.trackerMinutes.toFloat()) }

    AlertNotifySettings()
    HorizontalDivider()
    AlertSoundSettings()
    HorizontalDivider()

    Text("Signal strength", style = MaterialTheme.typography.titleSmall)
    Text("Alert when signal is stronger than ${rssi.roundToInt()} dBm")
    Slider(
        value = rssi, valueRange = -100f..-40f,
        onValueChange = { rssi = it },
        onValueChangeFinished = { prefs.rssiThreshold = rssi.roundToInt() },
    )
    Text("Weaker matches are still listed, just without an alert. Applies the next time you press Start.", style = MaterialTheme.typography.bodySmall, color = Muted)
    HorizontalDivider()

    var routersAlone by remember { mutableStateOf(prefs.routersAlone) }
    SettingRow(
        "Vehicle routers on their own",
        "Cradlepoint, Sierra AirLink, Peplink and Inseego routers are in police cars, but also in buses, shops and ATMs. Off " +
            "(recommended): they only alert when their name is a vehicle model's (like IBR900) or police or fire / EMS gear is " +
            "also nearby, and never once they've been seen in the same place on an earlier day. On: every one alerts.",
        routersAlone,
    ) { routersAlone = it; prefs.routersAlone = it }
    HorizontalDivider()

    SettingRow(
        "Police equipment traveling with me",
        "Police signatures seen in most minutes while you're moving.",
        followAlerts,
    ) { followAlerts = it; prefs.followAlerts = it }
    if (followAlerts) {
        Text("After ${followMinutes.roundToInt()} minutes nearby")
        Slider(
            value = followMinutes, valueRange = 2f..30f,
            onValueChange = { followMinutes = it },
            onValueChangeFinished = { prefs.followMinutes = followMinutes.roundToInt() },
        )
        Text("…while I've traveled at least %.1f %s".format(followDistance, if (usesMiles()) "mi" else "km"))
        Slider(
            value = followDistance, valueRange = 0.5f..10f,
            onValueChange = { followDistance = (it * 2).roundToInt() / 2f },
            onValueChangeFinished = { prefs.followDistanceM = followDistance * unit },
        )
    }
    HorizontalDivider()

    SettingRow(
        "Unknown tracker traveling with me",
        "AirTags away from their owner, Tile, SmartTag and Google Find Hub tags that stay with you while you move.",
        trackerAlerts,
    ) { trackerAlerts = it; prefs.trackerAlerts = it }
    if (trackerAlerts) {
        Text("After ${trackerMinutes.roundToInt()} minutes")
        Slider(
            value = trackerMinutes, valueRange = 5f..60f,
            onValueChange = { trackerMinutes = it },
            onValueChangeFinished = { prefs.trackerMinutes = trackerMinutes.roundToInt() },
        )
    }
}

@Composable
private fun CameraSettings() {
    val prefs = Prefs(LocalContext.current)
    var knownCameras by remember { mutableStateOf(prefs.knownCameras) }
    var cameraAlert by remember { mutableFloatStateOf(prefs.cameraAlertM) }
    var speedCameras by remember { mutableStateOf(prefs.speedCameras) }
    SettingRow(
        "Known cameras (online)",
        "Shows mapped Flock and other plate readers from OpenStreetMap / DeFlock, and alerts when you're driving toward one. " +
            "Downloads camera locations for your area (rounded to about 10 km) from OpenStreetMap, so it needs a data connection.",
        knownCameras,
    ) { knownCameras = it; prefs.knownCameras = it }
    CameraReportList()
    if (!knownCameras) return
    SettingRow(
        "Speed and red-light cameras",
        "Also shows (in amber) and alerts for speed cameras and red-light cameras mapped in OpenStreetMap - part of the same " +
            "download. Coverage depends on volunteers mapping them, so some are missing, especially mobile and new ones.",
        speedCameras,
    ) { speedCameras = it; prefs.speedCameras = it }
    if (prefs.autoOptimize) {
        Text(
            "Alert distance is set by Auto-optimize (Scanning): about 15 seconds before you reach a camera at your current speed " +
                "(${formatShortDistance(150.0)} to ${formatShortDistance(500.0)}).",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
    } else {
        Text("Alert ${formatShortDistance(cameraAlert.toDouble())} before a camera")
        Slider(
            value = cameraAlert, valueRange = 50f..800f,
            onValueChange = { cameraAlert = (it / 25).roundToInt() * 25f },
            onValueChangeFinished = { prefs.cameraAlertM = cameraAlert },
        )
    }
}

@Composable
private fun RadioSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    val auto = prefs.autoOptimize
    var rfEnabled by remember { mutableStateOf(prefs.rfEnabled) }
    var host by remember { mutableStateOf(prefs.rtlHost) }
    var port by remember { mutableStateOf(prefs.rtlPort.toString()) }
    var freqs by remember { mutableStateOf(prefs.rfFrequencies) }
    var threshold by remember { mutableFloatStateOf(prefs.rfThresholdDb) }
    var gain by remember { mutableFloatStateOf(prefs.rfGainTenthsDb / 10f) }
    var band700 by remember { mutableStateOf(prefs.band700) }
    var tires by remember { mutableStateOf(prefs.tireSensors) }
    var bandNpspac by remember { mutableStateOf(prefs.bandNpspac) }
    var band800 by remember { mutableStateOf(prefs.band800Shared) }
    var bandThreshold by remember { mutableFloatStateOf(prefs.bandThresholdDb) }
    var guide by remember { mutableStateOf(false) }
    if (guide) SdrGuideDialog(onClose = { guide = false })
    androidx.compose.material3.Button(onClick = { guide = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Setup guide: antenna and dongle, with diagrams")
    }
    var checkup by remember { mutableStateOf(false) }
    // Closing the check-up re-reads the alert line, which its Apply button may have changed.
    if (checkup) RadioCheckDialog(onClose = { checkup = false; bandThreshold = prefs.bandThresholdDb })
    androidx.compose.material3.OutlinedButton(onClick = { checkup = true }, modifier = Modifier.fillMaxWidth()) {
        Text("Radio check-up: is it working, what to change")
    }
    RfBetaNote()
    SettingRow(
        "RF monitoring (RTL-SDR)",
        if (auto) "Turned on by Auto-optimize whenever an RTL-SDR dongle is plugged in (or a remote receiver is set)."
        else "Needs a USB RTL-SDR dongle (Siren drives it itself), or rtl_tcp on another device.",
        checked = if (auto) AutoTune.rfEnabled(context, prefs) else rfEnabled,
        enabled = !auto,
    ) { rfEnabled = it; prefs.rfEnabled = it }
    Text("Changes apply the next time you press Start.", style = MaterialTheme.typography.bodySmall, color = Muted)
    HorizontalDivider()

    Text("Band watch", style = MaterialTheme.typography.titleSmall)
    Text(
        "Sweeps the frequencies police and fire radios transmit on - not the towers - and alerts on a strong " +
            "transmitter nearby. Works anywhere in the US without entering frequencies.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    BandSwitch("700 MHz public safety (799-805 MHz)", "Public safety only. Many statewide and county digital systems.", band700) {
        band700 = it; prefs.band700 = it
    }
    BandSwitch("800 MHz public-safety channels (821-824 MHz)", "Interoperability channels, public safety only.", bandNpspac) {
        bandNpspac = it; prefs.bandNpspac = it
    }
    BandSwitch("800 MHz shared (806-821 MHz)", "Many county systems, but also utilities and businesses - more false alarms.", band800) {
        band800 = it; prefs.band800Shared = it
    }
    var firstNet by remember { mutableStateOf(prefs.bandFirstNet) }
    BandSwitch(
        "FirstNet cellular (788-798 MHz)",
        "The phone / modem side of the public-safety LTE network: police car routers and officers' phones. AT&T phones can use it too, " +
            "so it's only a sign. Adds about 2 seconds to each sweep.",
        firstNet,
    ) { firstNet = it; prefs.bandFirstNet = it }
    var excluded by remember { mutableStateOf(prefs.rfExcluded) }
    androidx.compose.material3.OutlinedTextField(
        value = excluded, onValueChange = { excluded = it; prefs.rfExcluded = it },
        label = { Text("Never report these ranges (MHz)") },
        placeholder = { Text("e.g. 809.5-810 utility") },
        supportingText = { Text("One per line, \"low-high name\". For a nearby business or utility system that keeps showing up. ${prefs.excludedRanges().size} valid.") },
        modifier = Modifier.fillMaxWidth(),
    )
    HorizontalDivider()
    Text("Tire sensors", style = MaterialTheme.typography.titleSmall)
    BandSwitch(
        "Spot a car following you by its tire sensors",
        "Most cars' tires broadcast fixed IDs on 315 MHz. The same car's heard with you for 10+ minutes over 5+ km, at several places, " +
            "alerts - even an unmarked car. Your own car is learned automatically after two drives.",
        tires,
    ) { tires = it; prefs.tireSensors = it }
    if (prefs.tireStarts.isNotEmpty()) TextButton(onClick = { TireStarts.forget(context) }) { Text("Forget my car's tire sensors") }
    Text(
        "Not every car can be heard. Some newer cars (for example Teslas from about 2021 on) use Bluetooth tire sensors that " +
            "only talk to their own car, so neither the radio dongle nor Bluetooth scanning can pick them up. Other cars' " +
            "sensors are faint and send about once a minute while driving, so expect a few, not dozens; parking lots are best.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    HorizontalDivider()
    Text("Alert at %.0f dB above a channel's usual level".format(bandThreshold))
    Slider(
        value = bandThreshold, valueRange = Prefs.MIN_BAND_THRESHOLD_DB..35f,
        onValueChange = { bandThreshold = it },
        onValueChangeFinished = { prefs.bandThresholdDb = bandThreshold },
    )
    Text(
        "Higher means only transmitters very close to you. 15 dB is a good start; raise it if distant traffic sets it off. This doesn't affect tire sensors.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    HorizontalDivider()

    Text("Specific frequencies (optional)", style = MaterialTheme.typography.titleSmall)
    OutlinedTextField(
        value = freqs, onValueChange = { freqs = it; prefs.rfFrequencies = it },
        label = { Text("Frequencies to watch (MHz)") },
        placeholder = { Text("e.g. 155.475 County fire") },
        supportingText = { Text("One per line with a name (\"154.4300 County fire\"), or several separated by commas. Use the frequencies radios transmit on (\"input\"), from RadioReference. ${prefs.frequenciesHz().size} valid.") },
        modifier = Modifier.fillMaxWidth(),
    )
    Text("Trigger at %.0f dB above the noise floor".format(threshold))
    Slider(
        value = threshold, valueRange = 3f..30f,
        onValueChange = { threshold = it },
        onValueChangeFinished = { prefs.rfThresholdDb = threshold },
    )
    HorizontalDivider()

    Text("Receiver", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = host, onValueChange = { host = it.trim(); prefs.rtlHost = host },
            label = { Text("rtl_tcp host") }, singleLine = true, modifier = Modifier.weight(2f),
        )
        OutlinedTextField(
            value = port,
            onValueChange = { v -> port = v.filter(Char::isDigit); port.toIntOrNull()?.let { prefs.rtlPort = it } },
            label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
    Text("Leave as 127.0.0.1 for a dongle plugged into this phone.", style = MaterialTheme.typography.bodySmall, color = Muted)
    Text("Tuner gain %.1f dB".format(gain))
    Slider(
        value = gain, valueRange = 0f..49.6f,
        onValueChange = { gain = it },
        onValueChangeFinished = { prefs.rfGainTenthsDb = (gain * 10).roundToInt() },
    )
}

@Composable
private fun AiSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var enabled by remember { mutableStateOf(prefs.aiEnabled) }
    val activity by AiGuesser.activity.collectAsStateWithLifecycle()
    val known by AiGuesser.guesses.collectAsStateWithLifecycle()
    var status by remember { mutableStateOf<AiStatus?>(null) }
    var download by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(download) { status = AiEngine.status(context) }

    Text(
        "$APP_NAME asks Google's Gemini Nano, running entirely on this phone, what unidentified devices probably are. " +
            "Nothing is sent anywhere. Answers are marked ${AiGuesser.MARK} and are only suggestions - they never cause an alert. " +
            "With it on you also get: Ask and Summarize in History, What is this? in a device's details, Suggest a rule when " +
            "making a watch rule, and police-activity summaries (Police call data, and a searched place on the map).",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    SettingRow("Use on-device AI", "Off until you turn it on. Only works while $APP_NAME is open on screen - Android doesn't allow it in the background.", enabled) {
        enabled = it; prefs.aiEnabled = it
    }
    if (enabled) {
        var quiet by remember { mutableStateOf(prefs.aiQuietWeak) }
        SettingRow(
            "Second opinion on weak matches",
            "Low-confidence routers, printers and talk buttons whose name reads like a shop or home (\u201cThe Storage Center\u201d) stay listed but don't alert. Never adds an alert; police or fire / EMS gear nearby overrides it.",
            quiet,
        ) { quiet = it; prefs.aiQuietWeak = it }
        var onStop by remember { mutableStateOf(prefs.aiSummarizeOnStop) }
        SettingRow(
            "Summarize each scan when I stop",
            "When you stop scanning with $APP_NAME on screen, the AI writes a short recap of that whole scan from History.",
            onStop,
        ) { onStop = it; prefs.aiSummarizeOnStop = it }
    }
    HorizontalDivider()
    Text("Status: ${status?.text ?: "checking…"}")
    if (activity.isNotEmpty()) Text(activity, style = MaterialTheme.typography.bodySmall, color = Muted)
    // Only offer the download while the model is actually missing (or a download is under way).
    if (status == AiStatus.NeedsDownload || (status != AiStatus.Ready && download.isNotEmpty())) {
        OutlinedButton(
            enabled = download.isEmpty() || download.startsWith("Download failed"),
            onClick = {
                scope.launch { AiEngine.download(context).collect { download = it } }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Download the AI model") }
        if (download.isNotEmpty()) Text(download, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
    HorizontalDivider()
    Text("${known.size} kinds of device identified so far. Each kind is only asked about once.", style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = { AiGuesser.clear(context); AiSecondOpinion.clear(context) }, modifier = Modifier.fillMaxWidth()) { Text("Forget AI guesses") }
}

@Composable
private fun AlertSoundSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    Text("How sounds play", style = MaterialTheme.typography.titleSmall)
    Text(
        "Siren's own sounds, played from the phone's speaker. Music in the car is lowered briefly so you can hear them.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    var throughCar by remember { mutableStateOf(prefs.soundThroughCar) }
    SettingRow(
        "Play through the car when connected",
        "Off: always from the phone's own speaker. On: through the car or headphones, like navigation directions.",
        throughCar,
    ) { throughCar = it; prefs.soundThroughCar = it }
    var bubble by remember { mutableStateOf(Bubble.enabled(context) && Bubble.allowed(context)) }
    // Coming back from Android's "Display over other apps" page: on if it was allowed.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (Bubble.enabled(context) && !Bubble.allowed(context)) Bubble.setEnabled(context, false)
        bubble = Bubble.enabled(context) && Bubble.allowed(context)
        onPauseOrDispose { }
    }
    SettingRow(
        "Floating alert bubble",
        "A small bubble over other apps (Google Maps, Waze) while scanning: green all clear, orange something flagged, red an alert - " +
            "and a card for a few seconds with what was found, how far and how sure. Drag it anywhere; tap it to open Siren. " +
            "Needs Display over other apps.",
        bubble,
    ) {
        Bubble.setEnabled(context, it)
        if (it && !Bubble.allowed(context)) context.startActivity(Bubble.permissionIntent(context))
        bubble = it && Bubble.allowed(context)
    }
    var speak by remember { mutableStateOf(prefs.speakAlerts) }
    SettingRow(
        "Speak alerts",
        "Says what was found out loud (\u201cPolice equipment nearby, Axon body camera\u201d), for alerts whose Sound is on. Uses the phone's text-to-speech.",
        speak,
    ) { speak = it; prefs.speakAlerts = it }
    var whenSilent by remember { mutableStateOf(prefs.soundWhenSilent) }
    SettingRow(
        "Play even when the phone is on silent",
        "Uses the alarm volume instead of the navigation volume.",
        whenSilent,
    ) { whenSilent = it; prefs.soundWhenSilent = it }
}


/** Siren is open source: links to suggest features, report problems and read the code. */
@Composable
private fun SuggestButtons() {
    if (BuildConfig.REPO_URL.isEmpty()) return
    val context = LocalContext.current
    fun open(url: String) = runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
    HorizontalDivider()
    Text("Suggestions", style = MaterialTheme.typography.titleSmall)
    OutlinedButton(onClick = { open("${BuildConfig.REPO_URL}/issues/new/choose") }, modifier = Modifier.fillMaxWidth()) {
        Text("Suggest a feature or report a problem")
    }
    OutlinedButton(onClick = { open(BuildConfig.REPO_URL) }, modifier = Modifier.fillMaxWidth()) { Text("Source code") }
    Text(
        "Siren is open source (GPL-3.0). Suggestions, bug reports and new device signatures are welcome on its project page; " +
            "you can also change it for your own needs and share your version under the same license.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
}

/** Radio monitoring hasn't been tried with a real dongle yet: say so, and ask for feedback. */
@Composable
private fun RfBetaNote() = BetaFeedbackNote(
    "Beta: not yet tested with a real dongle",
    "Radio monitoring is built but hasn't been tried with an actual RTL-SDR dongle yet. If you try it, " +
        "you're a beta tester - thank you! Feedback on what works, what doesn't and what could be better " +
        "is very welcome and helps fix problems and improve it.",
)

/** A beta feature's note asking for feedback, with a link to the project page. Public edition only. */
@Composable
internal fun BetaFeedbackNote(title: String, text: String) {
    if (BuildConfig.REPO_URL.isEmpty()) return // only the public edition asks testers for feedback
    val context = LocalContext.current
    androidx.compose.material3.Card {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("${BuildConfig.REPO_URL}/issues/new/choose"))
                    )
                }
            }) { Text("Send feedback") }
        }
    }
}

@Composable
private fun Credits() {
    HorizontalDivider()
    Text("About", style = MaterialTheme.typography.titleSmall)
    Text(
        (if (BuildConfig.AUTHOR.isNotEmpty()) "Siren was created by ${BuildConfig.AUTHOR} and built with Claude, Anthropic's AI assistant."
        else "Siren was built with Claude, Anthropic's AI assistant.") +
            " Maps © OpenStreetMap contributors. Tire-sensor and aircraft (Mode S) decoders and radio time-slot detection from RF Sentinel " +
            "(GPL-3.0), after rtl_433 and dump1090.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
}

@Composable
private fun AirSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    var drones by remember { mutableStateOf(prefs.airDrones) }
    var aircraft by remember { mutableStateOf(prefs.airAircraft) }
    var showAll by remember { mutableStateOf(prefs.airShowAll) }
    val unit = if (usesMiles()) 1f else 1.609f
    var miles by remember { mutableFloatStateOf(prefs.airAlertMiles) }
    SettingRow(
        "Drones (Remote ID)",
        "Most drones must broadcast their position, height and often their operator's position over Bluetooth and Wi-Fi. " +
            "Siren listens for it while scanning - no internet needed. Alerts once per drone, then again after 30 minutes.",
        drones,
    ) { drones = it; prefs.airDrones = it }
    if (drones) {
        var nanOn by remember { mutableStateOf(prefs.airNan) }
        val nanOk = remember { NanRemoteId.supported(context) }
        val askNearby = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
        ) { granted -> if (!granted) { nanOn = false; prefs.airNan = false } }
        SettingRow(
            "Also listen over Wi-Fi Aware",
            if (nanOk) "Many newer drones (DJI, most EU models) send Remote ID over Wi-Fi Aware, which ordinary Wi-Fi scanning can't hear. " +
                "Listen only - nothing is sent. Starts with the next scan." + (if (nanOn) " Now: ${NanRemoteId.lastStatus}." else "")
            else "This phone doesn't support Wi-Fi Aware.",
            nanOn && nanOk, enabled = nanOk,
        ) {
            nanOn = it; prefs.airNan = it
            if (it && android.os.Build.VERSION.SDK_INT >= 33 &&
                androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.NEARBY_WIFI_DEVICES) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) askNearby.launch(android.Manifest.permission.NEARBY_WIFI_DEVICES)
        }
    }
    HorizontalDivider()
    SettingRow(
        "Police aircraft",
        "Checks the free community ADS-B feed at adsb.lol every 30 seconds for helicopters and planes registered to police, " +
            "sheriffs, state patrols and federal law enforcement, plus city, county and state government aircraft (shown as " +
            "possible police or first responder). Needs a data connection; the feed is only told your area, " +
            "rounded to about 10 km. Aircraft can switch ADS-B off, so no alert doesn't mean none overhead.",
        aircraft,
    ) { aircraft = it; prefs.airAircraft = it }
    if (aircraft) {
        var source by remember { mutableStateOf(prefs.airSource) }
        Text("Aircraft from", style = MaterialTheme.typography.titleSmall)
        listOf(
            "auto" to "Automatic: online, and the radio dongle when there's no internet",
            "online" to "Online feed only",
            "dongle" to "Radio dongle only (1090 MHz, no internet used)",
        ).forEach { (key, label) ->
            Row(
                Modifier.fillMaxWidth().clickable { source = key; prefs.airSource = key },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.RadioButton(selected = source == key, onClick = { source = key; prefs.airSource = key })
                Text(label)
            }
        }
        Text(
            "The dongle hears aircraft within reach of your antenna (about 5-15 mi for low helicopters from a car, farther for high planes), " +
                "updates about every 15 seconds and needs no data. It takes turns with the police bands and tire sensors, so each gets a little less " +
                "time. Short antenna arms (about 2.75 in / 6.9 cm each) or a wideband antenna work best on 1090 MHz. Aircraft without an ADS-B " +
                "position are listed as \"position unknown\".",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
        Text("Alert within %.0f %s".format(miles * unit, if (usesMiles()) "mi" else "km"))
        Slider(
            value = miles, valueRange = 1f..20f,
            onValueChange = { miles = it.roundToInt().toFloat() },
            onValueChangeFinished = { prefs.airAlertMiles = miles },
        )
        Text(
            "Police aircraft further away still show in the Air tab, up to about 35 miles (55 km).",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
        SettingRow(
            "Show all aircraft",
            "Also list every other aircraft in the area, in grey and without alerts - handy to check the feed is working. Off: only law-enforcement aircraft.",
            showAll,
        ) { showAll = it; prefs.airShowAll = it }
    }
    HorizontalDivider()
    AircraftDetailsSettings()
}

/** The optional US aircraft registry download, and online lookups at hexdb.io. */
/** The optional US fatal-crash download (NHTSA FARS) and its "deadly stretch ahead" warning. */
@Composable
private fun FatalCrashSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var installed by remember { mutableStateOf(FatalCrashes.installed(context)) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableFloatStateOf(-1f) }
    var message by remember { mutableStateOf<String?>(null) }
    var alerts by remember { mutableStateOf(prefs.fatalCrashAlerts) }
    Text("Fatal crashes (whole US)", style = MaterialTheme.typography.titleMedium)
    Text(
        "Every fatal crash on US public roads in recent years, from NHTSA's national records (FARS) - including rural " +
            "roads that have no city data. A separate download (about 3 MB, kept compressed). Places where more than one " +
            "person died show as crash spots on the map; single crashes show when you zoom in. The records are published " +
            "about a year and a half late, so the newest crashes aren't in it yet.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    if (installed) Text(
        "Downloaded · crashes from ${FatalCrashes.years(context) ?: "?"} · %.1f MB".format(FatalCrashes.sizeBytes(context) / 1e6),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (busy) {
        if (done >= 0f) androidx.compose.material3.LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth())
        else androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = !busy, onClick = {
            busy = true; done = -1f; message = null
            scope.launch {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        FatalCrashes.download(context) { read, total -> if (total > 0) done = (read.toFloat() / total).coerceIn(0f, 1f) }
                        lastKnownLocation(context)?.let { FatalCrashes.refreshAround(context, it.latitude, it.longitude) }
                    }
                }
                busy = false
                installed = FatalCrashes.installed(context)
                message = result.fold({ "Done." }, { "Download failed: ${it.message ?: it.javaClass.simpleName}. Check the internet connection and try again." })
            }
        }) { Text(if (installed) "Update" else "Download (3 MB)") }
        if (installed) TextButton(enabled = !busy, onClick = {
            FatalCrashes.delete(context); installed = false; message = "Deleted."
        }) { Text("Delete") }
    }
    if (installed) SettingRow(
        "Warn about deadly stretches ahead",
        "While driving, a warning before a place where people died in ${FatalCrashes.ALERT_MIN} or more separate crashes. " +
            "Its sound and notification follow the crash hotspot switches in Settings > Alerts.",
        alerts,
    ) { alerts = it; prefs.fatalCrashAlerts = it }
}

@Composable
private fun AircraftDetailsSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var installed by remember { mutableStateOf(AircraftRegistry.installed(context)) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableFloatStateOf(-1f) }
    var message by remember { mutableStateOf<String?>(null) }
    var hexdb by remember { mutableStateOf(prefs.hexdbLookups) }
    Text("Aircraft details", style = MaterialTheme.typography.titleMedium)
    Text(
        "Make, model, year built, engine, seats, owner and home base for every US-registered aircraft, from the FAA's public " +
            "registry. It's a separate download (about 8 MB, 21 MB on the phone) so Siren itself stays small; after that, " +
            "looking aircraft up needs no internet. Used in flight details and for aircraft on the map.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    if (installed) {
        Text(
            "Downloaded · FAA data from ${AircraftRegistry.dataDate(context) ?: "unknown date"} · %.0f MB".format(AircraftRegistry.sizeBytes(context) / 1e6),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (busy) {
        if (done >= 0f) androidx.compose.material3.LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth())
        else androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = !busy, onClick = {
            busy = true; done = -1f; message = null
            scope.launch {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        AircraftRegistry.download(context) { read, total -> if (total > 0) done = (read.toFloat() / total).coerceIn(0f, 1f) }
                    }
                }
                busy = false
                installed = AircraftRegistry.installed(context)
                message = result.fold({ "Done." }, { "Download failed: ${it.message ?: it.javaClass.simpleName}. Check the internet connection and try again." })
            }
        }) { Text(if (installed) "Update" else "Download (8 MB)") }
        if (installed) TextButton(enabled = !busy, onClick = {
            AircraftRegistry.delete(context); installed = false; message = "Deleted."
        }) { Text("Delete") }
    }
    SettingRow(
        "Online details (hexdb.io)",
        "Also asks hexdb.io, a free online aircraft database, for friendlier type names, the airline actually flying a " +
            "leased plane, and aircraft from outside the US. It's told the aircraft's ID code when you open its details. " +
            "hexdb.io isn't open-source or open data" + (if (BuildConfig.PUBLIC_EDITION) ", so this is off unless you turn it on." else "."),
        hexdb,
    ) { hexdb = it; prefs.hexdbLookups = it }
}

/** Warns when the phone switches Bluetooth off by itself, which stops Bluetooth scanning. */
@Composable
private fun AutoOffWarning() {
    val context = LocalContext.current
    var times by remember { mutableStateOf(AutoOff.recentBluetoothOffs(context)) }
    if (times == 0) return
    androidx.compose.material3.Card {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Bluetooth was switched off while scanning ($times time${if (times == 1) "" else "s"} this week)",
                style = MaterialTheme.typography.titleSmall, color = Warn,
            )
            Text(
                "If that wasn't you, your phone is probably turning Bluetooth off by itself when nothing is connected - Siren " +
                    "only listens, so it doesn't count, and Bluetooth scanning stops until it's back on. To keep it on (GrapheneOS " +
                    "and some other phones): ${AutoOff.BLUETOOTH_SETTING} > Never.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = { AutoOff.dismiss(context); times = 0 }) { Text("Dismiss") }
        }
    }
}

/** Cameras ahead of time: download every camera within a radius, kept offline (after RF Sentinel). */
@Composable
private fun CameraBulkSection() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val state by CameraBulk.state.collectAsStateWithLifecycle()
    var km by remember { mutableStateOf(CameraBulk.radiusKm(context).toFloat()) }
    var bytes by remember(state) { mutableStateOf(KnownCameras.cacheBytes(context)) }
    val miles = usesMiles()
    Text("Cameras ahead of time", style = MaterialTheme.typography.titleSmall)
    Text(
        "Downloads every plate reader, speed and red-light camera within this distance now, so they're on the map and warn you " +
            "even with no signal. Refreshed weekly on Wi-Fi. Plate readers come from DeFlock's files (no location is sent); speed " +
            "and red-light cameras from OpenStreetMap, which only learns the area rounded to about 10 km.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    Text("Within ${if (miles) "${(km / 1.609f).roundToInt()} mi" else "${km.roundToInt()} km"} of where you are")
    Slider(
        value = km, onValueChange = { km = it }, valueRange = CameraBulk.RADIUS_KM.first.toFloat()..CameraBulk.RADIUS_KM.last.toFloat(),
        onValueChangeFinished = { CameraBulk.setRadiusKm(context, km.roundToInt()) },
    )
    when (val s = state) {
        is CameraBulk.State.Working -> {
            Text(s.step, style = MaterialTheme.typography.bodySmall)
            androidx.compose.material3.LinearProgressIndicator(progress = { s.fraction }, modifier = Modifier.fillMaxWidth())
        }
        is CameraBulk.State.Failed -> Text("Download failed: ${s.reason}", style = MaterialTheme.typography.bodySmall, color = Warn)
        is CameraBulk.State.Done -> Text(
            "${s.cameras} cameras downloaded" + if (s.speedSkipped) " (speed cameras skipped - the server was busy; next refresh)" else "",
            style = MaterialTheme.typography.bodySmall,
        )
        CameraBulk.State.Idle -> CameraBulk.lastAt(context).takeIf { it > 0 }?.let {
            Text(
                "${CameraBulk.lastCount(context)} cameras, last downloaded " +
                    java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it)),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    Text("Camera storage: ${"%.1f".format(java.util.Locale.US, bytes / 1_000_000.0)} MB", style = MaterialTheme.typography.bodySmall, color = Muted)
    OutlinedButton(
        enabled = state !is CameraBulk.State.Working,
        onClick = {
            val loc = runCatching {
                val lm = context.getSystemService(android.location.LocationManager::class.java)
                @Suppress("MissingPermission")
                listOf(android.location.LocationManager.GPS_PROVIDER, android.location.LocationManager.NETWORK_PROVIDER)
                    .mapNotNull { lm?.getLastKnownLocation(it) }.maxByOrNull { it.time }
            }.getOrNull()
            if (loc == null) CameraBulk.state.value = CameraBulk.State.Failed("no location yet - press Start for a moment first")
            else scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                CameraBulk.setRadiusKm(context, km.roundToInt())
                CameraBulk.download(context, loc.latitude, loc.longitude, km.roundToInt())
                bytes = KnownCameras.cacheBytes(context)
            }
        },
    ) { Text("Download around me now") }
}

/**
 * A scan the car starts runs with Siren in the background, where Android only gives location to
 * apps allowed it "all the time". Asked here, only for this feature.
 */
@Composable
private fun CarStartLocation() {
    if (android.os.Build.VERSION.SDK_INT < 29) return
    val context = LocalContext.current
    fun granted() = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    var always by remember { mutableStateOf(granted()) }
    // Back from Android's settings page: check again.
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { always = granted(); onPauseOrDispose { } }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { ok ->
        always = ok || granted()
        // Asked before and turned down: Android won't show the question again, so open Siren's page.
        if (!always) runCatching {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", context.packageName, null)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    if (always) {
        Text("Location: allowed all the time, so scans your car starts get GPS too.", style = MaterialTheme.typography.bodySmall, color = Muted)
        return
    }
    Text(
        "Scans your car starts run in the background, where Android only gives location to apps allowed it \"all the time\". " +
            "Without it they run with no GPS: no camera, hotspot or aircraft alerts and no follow detection until you open Siren. " +
            "Siren still only uses location while it's scanning.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
    )
    androidx.compose.material3.Button(onClick = { ask.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) }, modifier = Modifier.fillMaxWidth()) {
        Text("Allow location all the time")
    }
    Text("Android opens a settings page: choose \"Allow all the time\", then come back.", style = MaterialTheme.typography.bodySmall, color = Muted)
}

/** Start in the car: pick the car's Bluetooth; scanning starts when it connects (after RF Sentinel). */
@Composable
private fun CarStartSettings() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(CarStart.enabled(context)) }
    var record by remember { mutableStateOf(CarStart.record(context)) }
    var cars by remember { mutableStateOf(CarStart.cars(context)) }
    Text("Start in the car", style = MaterialTheme.typography.titleSmall)
    SettingRow(
        "Start scanning when my car connects",
        "Scanning starts when the phone connects to your car's Bluetooth and stops when it disconnects (only if the car started it). " +
            "Your car is remembered on this phone only.",
        on,
    ) { on = it; CarStart.setEnabled(context, it) }
    if (on) {
        CarStartLocation()
        val paired = remember { CarStart.paired(context) }
        Text("Which is your car?", style = MaterialTheme.typography.bodyMedium)
        if (paired.isEmpty()) Text(
            "No paired Bluetooth devices yet - pair the phone with your car first (or allow Nearby devices for Siren).",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
        // A drop-down, so a long list of paired headphones, watches and speakers doesn't fill the page.
        if (paired.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            val names = paired.filter { it.first in cars }.map { it.second }
            androidx.compose.foundation.layout.Box {
                OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (names.isEmpty()) "Pick your car" else names.joinToString(", "),
                        modifier = Modifier.weight(1f), maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(" \u25BE")
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = open, onDismissRequest = { open = false },
                    modifier = Modifier.heightIn(max = 360.dp),
                ) {
                    paired.forEach { (address, name) ->
                        val picked = address in cars
                        // Stays open after a tap, so more than one car can be picked.
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(name) },
                            leadingIcon = { androidx.compose.material3.Checkbox(checked = picked, onCheckedChange = null) },
                            onClick = {
                                cars = if (picked) cars - address else cars + address
                                CarStart.setCars(context, cars)
                            },
                        )
                    }
                }
            }
            if (names.isEmpty()) Text(
                "Nothing picked yet: scanning won't start by itself until you pick your car.",
                style = MaterialTheme.typography.bodySmall, color = Warn,
            )
        }
        SettingRow("Record the drive", "Saves the route of a scan the car started (Map > Layers > Drives), even if Record my drives is off.", record) {
            record = it; CarStart.setRecord(context, it)
        }
    }
}

/** One row per kind of alert, with its Sound and Notify switches side by side. */
@Composable
private fun AlertNotifySettings() {
    val context = LocalContext.current
    Text("Alerts", style = MaterialTheme.typography.titleSmall)
    Text(
        "With both off, an alert makes no sound and no notification - it still shows in Siren's lists and on the map.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    var snoozeLen by remember { mutableStateOf(Snooze.minutesSetting(context)) }
    Text("Snooze length", style = MaterialTheme.typography.bodyMedium)
    Text(
        "Tapping the speaker on the main screen (or Snooze all on an alert) silences every alert for this long. Hold the speaker for other lengths.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        Snooze.CHOICES.forEach { m ->
            FilterChip(selected = snoozeLen == m, onClick = { snoozeLen = m; Snooze.setMinutesSetting(context, m) }, label = { Text("$m min") })
        }
    }
    AlertNotify.Kind.entries.forEach { kind ->
        var sound by remember { mutableStateOf(AlertNotify.soundOn(context, kind)) }
        var notify by remember { mutableStateOf(AlertNotify.enabled(context, kind)) }
        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(kind.label, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    AlertSound.play(context, kind.tone, force = true)
                    if (Prefs(context).speakAlerts) Speaker.say(context, Speaker.spoken(kind.label))
                }) { Text("Test") }
                Spacer(Modifier.weight(1f))
                Text("Sound", style = MaterialTheme.typography.bodySmall, color = Muted)
                Switch(checked = sound, onCheckedChange = { sound = it; AlertNotify.setSound(context, kind, it) }, modifier = Modifier.padding(start = 6.dp, end = 14.dp))
                Text("Notify", style = MaterialTheme.typography.bodySmall, color = Muted)
                Switch(checked = notify, onCheckedChange = { notify = it; AlertNotify.setEnabled(context, kind, it) }, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Bigger map text for people who find street names hard to read. */
@Composable
private fun MapTextSetting() {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(Prefs(context).mapTextScale) }
    Text("Map", style = MaterialTheme.typography.titleSmall)
    MapStylePicker()
    Text(
        "Vector draws street names as text, so they stay sharp at any zoom. OpenStreetMap is the classic map. Both use " +
            "OpenStreetMap data; heatmap and recorded drives are under Layers on the map.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    Text("Map text size", style = MaterialTheme.typography.titleSmall)
    Text(
        "Makes street and place names bigger. On the OpenStreetMap map the names are part of the map pictures, so " +
            "larger sizes there show less of the area at once and look a little softer.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        MapText.SIZES.forEach { (value, label) ->
            androidx.compose.material3.FilterChip(
                selected = scale == value,
                onClick = { scale = value; MapText.set(context, value) },
                label = { Text(label) },
            )
        }
    }
}

/** Police call data that cities publish, downloaded automatically near each covered city. */
@Composable
private fun PoliceDataSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    var on by remember { mutableStateOf(prefs.policeData) }
    var alerts by remember { mutableStateOf(prefs.hotspotAlerts) }
    var live by remember { mutableStateOf(prefs.liveCalls) }
    var crashAlerts by remember { mutableStateOf(prefs.crashAlerts) }
    var crime by remember { mutableStateOf(prefs.crimeAlerts) }
    androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PoliceData.ensureLoaded(context) } }
    val feeds by PoliceData.feeds.collectAsStateWithLifecycle()
    val status by PoliceData.status.collectAsStateWithLifecycle()
    if (on && AiAsk.available(context)) {
        var summary by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { summary = true }, modifier = Modifier.fillMaxWidth()) { Text("Summarize police activity near me (AI)") }
        if (summary) AiAnswerDialog(
            "Police activity near you", onDismiss = { summary = false },
            empty = "No police calls or hotspots downloaded near you yet. Siren fetches them while scanning in a covered city.",
        ) { ctx -> lastKnownLocation(ctx)?.let { policeSummaryPrompt(it.latitude, it.longitude, "within 5 miles of the person") } }
    }
    SettingRow(
        "Police call data (online)",
        "Some cities publish their police calls as open data. Near one, Siren downloads it automatically: past " +
            "traffic stops become hotspots on the map (red), and live calls show where police are now (blue). " +
            "It downloads each city's whole data set, so the city isn't told where you are. More cities are " +
            "added to the list on GitHub over time - no app update needed.",
        on,
    ) { on = it; prefs.policeData = it }
    if (!on) return
    SettingRow(
        "Hotspot alerts",
        "While driving, alerts (with the camera chime) when you head toward a place with frequent traffic stops - " +
            "at least 10 in the last 3 months - at most every 30 minutes per place.",
        alerts,
    ) { alerts = it; prefs.hotspotAlerts = it }
    if (alerts) {
        var byTime by remember { mutableStateOf(prefs.hotspotTimeOfDay) }
        SettingRow(
            "Only at busy times of day",
            "Alert only when stops at that place are common around this hour (within an hour either side), using the times in the " +
                "city's data. Places whose data has no times still alert any time.",
            byTime,
        ) { byTime = it; prefs.hotspotTimeOfDay = it }
    }
    SettingRow(
        "Crime hotspots (car break-ins, car thefts, robberies)",
        "Places where these were reported often in the last 90 days, from the city's own data (New Orleans and Dallas so far), " +
            "shown in purple. When you've been parked a minute near one, Siren says so (\u201cCar break-ins reported often near here: 38 " +
            "in the last 90 days\u201d); robbery spots warn at night, on foot or stopped. Only the kinds of crime that matter where " +
            "you park or walk - not a judgement of the neighbourhood. Off until you turn it on.",
        crime,
    ) { crime = it; prefs.crimeAlerts = it }
    SettingRow(
        "Crash hotspot alerts",
        "Where a state publishes its crash reports (Utah so far), places with many crashes show in orange. This alerts " +
            "when you head toward one with at least 15 - handy on unfamiliar roads. Off by default, since busy highways have many.",
        crashAlerts,
    ) { crashAlerts = it; prefs.crashAlerts = it }
    SettingRow(
        "Live police calls",
        "Where a city publishes active calls, shows them on the map, refreshed every 2 minutes. Their addresses are " +
            "placed on the map using OpenStreetMap's address search.",
        live,
    ) { live = it; prefs.liveCalls = it }
    HorizontalDivider()
    Text("Cities", style = MaterialTheme.typography.titleSmall)
    feeds.forEach { f ->
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(f.name, style = MaterialTheme.typography.bodyMedium)
            Text(
                (if (f.live) "Live calls" else if (f.kind == "crashes") "Crash hotspots" else "Traffic-stop hotspots") +
                    " · updated ${f.updated} · " +
                    (status[f.id] ?: if (f.bounds != null) "downloads the area around you while you're in the state"
                    else "downloads when you're within ${f.radiusKm.toInt()} km"),
                style = MaterialTheme.typography.bodySmall, color = Muted,
            )
        }
    }
    Text(
        "Hotspots show where stops happened, not where police are right now. Data comes from each city as published; " +
            "some calls are left out or delayed by the city.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    PoliceData.suggestPlaceUrl(null)?.let { url ->
        HorizontalDivider()
        Text(
            "Know a city, county or state that publishes police calls or crash reports? Suggest it - once it's on the list, " +
                "every Siren gets it within a day.",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
        OutlinedButton(onClick = {
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        }) { Text("Suggest a place to add") }
    }
}

/** What Siren keeps on the phone, and limits for it. */
@Composable
private fun StorageSettings() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    CameraBulkSection()
    HorizontalDivider()
    var limit by remember { mutableStateOf(Prefs(context).mapCacheMb) }
    var refresh by remember { mutableStateOf(0) }
    var mapBytes by remember { mutableStateOf(-1L) }
    var policeBytes by remember { mutableStateOf(-1L) }
    var registryBytes by remember { mutableStateOf(-1L) }
    var crashBytes by remember { mutableStateOf(-1L) }
    androidx.compose.runtime.LaunchedEffect(refresh) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            crashBytes = FatalCrashes.sizeBytes(context)
            mapBytes = MapCache.sizeBytes(context)
            policeBytes = PoliceData.sizeBytes(context)
            registryBytes = AircraftRegistry.sizeBytes(context)
        }
    }
    fun mb(b: Long) = when {
        b < 0 -> "…"
        b < 1_000_000 -> "%.0f KB".format(b / 1e3)
        else -> "%.0f MB".format(b / 1e6)
    }
    fun background(work: () -> Unit) {
        scope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { work() }
            refresh++
        }
    }

    Text("Map pictures", style = MaterialTheme.typography.titleSmall)
    Text(
        "Areas you've looked at are kept so they load without data next time. Using ${mb(mapBytes)}; when the limit is " +
            "reached, the oldest go first.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    Text("Keep up to", style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        MapCache.SIZES.forEach { size ->
            androidx.compose.material3.FilterChip(
                selected = limit == size,
                onClick = { limit = size; background { MapCache.setLimit(context, size) } },
                label = { Text("$size MB") },
            )
        }
    }
    OutlinedButton(onClick = { background { MapCache.clear(context) } }) { Text("Clear map pictures") }
    HorizontalDivider()

    Text("Police and crash data", style = MaterialTheme.typography.titleSmall)
    Text(
        "Hotspots, live calls and looked-up addresses for the places you've been: ${mb(policeBytes)}. Cleared data " +
            "downloads again when you're back in a covered area.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    OutlinedButton(onClick = { scope.launch { PoliceData.clear(context); refresh++ } }) { Text("Clear police and crash data") }
    HorizontalDivider()

    Text("Aircraft registry", style = MaterialTheme.typography.titleSmall)
    Text(
        if (registryBytes == 0L) "Not downloaded (Settings > Aircraft, drones & radio)."
        else "${mb(registryBytes)} - the optional US aircraft details download.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    if (registryBytes > 0) OutlinedButton(onClick = { background { AircraftRegistry.delete(context) } }) { Text("Delete aircraft registry") }
    HorizontalDivider()

    Text("Fatal crashes", style = MaterialTheme.typography.titleSmall)
    Text(
        if (crashBytes == 0L) "Not downloaded (Settings > Police & crash data)."
        else "${mb(crashBytes)} - the optional US fatal-crash download.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    if (crashBytes > 0) OutlinedButton(onClick = { background { FatalCrashes.delete(context) } }) { Text("Delete fatal crashes") }
    HorizontalDivider()
    Text(
        "Your detection history and settings are kept until you delete them (History tab > Delete, or uninstalling Siren).",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
}

/** Search together: the name others see, and a MeshCore radio for long-range searches. */
@android.annotation.SuppressLint("MissingPermission")
@Composable
private fun SearchTogetherSettings() {
    val context = LocalContext.current
    val prefs = Prefs(context)
    var name by remember { mutableStateOf(prefs.searchName) }
    androidx.compose.material3.OutlinedTextField(
        value = name, onValueChange = { name = it.take(24); prefs.searchName = name },
        label = { Text("Your name (other searchers see it)") }, singleLine = true,
    )
    HorizontalDivider()
    Text("Mesh radios", style = MaterialTheme.typography.titleSmall)
    Text(
        "Tick the MeshCore or Meshtastic radio you'll carry, and searches also reach other searchers miles away without " +
            "phone signal - slower, every 20 seconds or so. Siren connects to the radio itself while a search runs, so its " +
            "own app is disconnected until you stop. Tick two (a MeshCore and a Meshtastic radio) and your phone passes " +
            "messages between them, so a mixed team hears each other. Pair a radio with this phone first (in its app or " +
            "Bluetooth settings).",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    var showAll by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(prefs.meshRadios) }
    val paired = remember {
        runCatching {
            context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.bondedDevices
                ?.filter { it.type != android.bluetooth.BluetoothDevice.DEVICE_TYPE_CLASSIC }
                ?.map { Radio(it.address, it.name ?: it.address, MeshRadios.looksLikeRadio(it), MeshRadios.kind(it)) }?.sortedBy { it.label }
        }.getOrNull().orEmpty()
    }
    // Earbuds, watches and cars are paired too: only mesh radios unless asked (and any already ticked).
    val shown = paired.filter { showAll || it.mesh || it.address in chosen }
    fun toggle(addr: String) {
        chosen = if (addr in chosen) chosen - addr else chosen + addr
        prefs.meshRadios = chosen
    }
    shown.forEach { r ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { toggle(r.address) }) {
            androidx.compose.material3.Checkbox(checked = r.address in chosen, onCheckedChange = { toggle(r.address) })
            Column {
                Text(r.label)
                Text(
                    when (r.kind) {
                        MeshRadios.Kind.MESHCORE -> "MeshCore"
                        MeshRadios.Kind.MESHTASTIC -> "Meshtastic"
                        MeshRadios.Kind.UNKNOWN -> if (r.mesh) "kind checked when a search starts" else "not a known radio"
                    },
                    style = MaterialTheme.typography.bodySmall, color = Muted,
                )
            }
        }
    }
    if (shown.isEmpty()) Text(
        if (paired.isEmpty()) "No paired Bluetooth LE devices yet." else "No mesh radios among this phone's paired devices.",
        style = MaterialTheme.typography.bodySmall,
    )
    if (!showAll && paired.size > shown.size) TextButton(onClick = { showAll = true }) { Text("Show all paired devices") }
    Text(
        "Siren adds a private search channel to the radio (its key comes from the search code) and removes it afterwards. " +
            "Its messages are data, so they don't show up as chat.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
}

private data class Radio(val address: String, val label: String, val mesh: Boolean, val kind: MeshRadios.Kind)

/** The public edition's updates: check GitHub on request and open the release page. */
@Composable
private fun PublicUpdateSettings() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val fromProject = remember { GitHubUpdates.signedByProject(context) }
    var message by remember { mutableStateOf<String?>(null) }
    var newer by remember { mutableStateOf<GitHubUpdates.Latest?>(null) }
    var checking by remember { mutableStateOf(false) }
    fun open(url: String) = runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
    Text("Updates", style = MaterialTheme.typography.titleSmall)
    if (!fromProject) {
        Text(
            "Version ${appVersion(context)}, installed from F-Droid (or another store), so it updates there - a copy from " +
                "GitHub can't install over it.",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
        return
    }
    Text(
        "Version ${appVersion(context)}. Siren doesn't update itself: check here, then download the new version from the " +
            "release page and open it to install. Your data is kept.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = !checking, onClick = {
            checking = true; message = null; newer = null
            scope.launch {
                val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { GitHubUpdates.latest() } }
                checking = false
                r.onSuccess { latest ->
                    if (GitHubUpdates.compare(latest.version, BuildConfig.VERSION_NAME) > 0) {
                        newer = latest; message = "Siren ${latest.version} is available."
                    } else message = "You're up to date."
                }.onFailure { message = "Couldn't check - is there an internet connection?" }
            }
        }) { Text(if (checking) "Checking…" else "Check for updates") }
        OutlinedButton(onClick = { open(newer?.url ?: GitHubUpdates.releasesUrl) }) {
            Text(if (newer != null) "Get ${newer!!.version}" else "Latest release")
        }
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    Text(
        "Checking asks GitHub for the newest version number; nothing else is sent. Or add this project to Obtainium to " +
            "get updates automatically.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
}

/** Spots saved with Report camera on the map, to add to DeFlock / OpenStreetMap. */
@Composable
private fun CameraReportList() {
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { CameraReports.load(context) }
    val spots by CameraReports.spots.collectAsStateWithLifecycle()
    fun open(url: String) = runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
    HorizontalDivider()
    Text("Cameras to report (${spots.size})", style = MaterialTheme.typography.titleSmall)
    Text(
        "Passed a camera that isn't on the map? Tap Report camera on the map to save the spot, then add it here: DeFlock " +
            "opens its map at the spot (it shows how to add one), or add it in OpenStreetMap yourself. Once it's in " +
            "OpenStreetMap, every Siren shows it. Spots stay on this phone.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    val fmt = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
    spots.sortedByDescending { it.time }.forEach { s ->
        Column(Modifier.padding(vertical = 4.dp)) {
            Text(
                fmt.format(java.util.Date(s.time)) + (s.heading?.let { " · heading ${compass(it)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("%.5f, %.5f".format(java.util.Locale.US, s.lat, s.lon), style = MaterialTheme.typography.bodySmall, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { open(CameraReports.deflockUrl(s)) }) { Text("DeFlock") }
                TextButton(onClick = { open(CameraReports.osmEditUrl(s)) }) { Text("OpenStreetMap") }
                TextButton(onClick = { CameraReports.remove(context, s) }) { Text("Done") }
            }
        }
    }
}
