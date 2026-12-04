package app.sirenscout

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * First-time setup (on a new install) and the tour of the app (after setup, from a one-time offer
 * for people who updated, or from Settings > Data, AI & help).
 */
object Onboarding {
    enum class Stage { NONE, SETUP, TOUR }

    /** What to show over the app; Settings sets it to replay the tour or setup. */
    val stage = MutableStateFlow(Stage.NONE)

    /** A brand-new install that hasn't been through setup. */
    fun needsSetup(context: Context): Boolean {
        if (Prefs(context).setupDone) return false
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() ?: return false
        return info.firstInstallTime == info.lastUpdateTime
    }

    /** People who updated (no setup) get a one-time card offering the tour. */
    fun offerTour(context: Context) = Prefs(context).let { !it.tourOffered && !needsSetup(context) }

    fun init(context: Context) {
        if (stage.value == Stage.NONE && needsSetup(context)) stage.value = Stage.SETUP
    }
}

private class SetupPage(val title: String, val content: @Composable () -> Unit)

/** The pages of first-time setup; Skip or Next on each, everything changeable later in Settings. */
@Composable
fun SetupWizard(onDone: (takeTour: Boolean) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val pages = listOf(
        SetupPage("Welcome to Siren") { WelcomePage() },
        SetupPage("Permissions") { PermissionsPage() },
        SetupPage("What to alert on") { AlertsPage() },
        SetupPage("Optional downloads") { DownloadsPage(prefs) },
        SetupPage("Easy to read") { ReadingPage() },
        SetupPage("Extras") { ExtrasPage() },
    )
    val pager = rememberPagerState { pages.size + 1 }
    val scope = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Setup · ${minOf(pager.currentPage + 1, pages.size)} of ${pages.size}", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.weight(1f))
                TextButton(onClick = { onDone(false) }) { Text("Skip setup") }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.Top) { i ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (i < pages.size) {
                        Text(pages[i].title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        pages[i].content()
                    } else {
                        Text("All set", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Everything here can be changed later in Settings. Press Start on the main screen to begin scanning.")
                        Text("Want a two-minute tour of the app first?")
                        Button(onClick = { onDone(true) }, modifier = Modifier.fillMaxWidth()) { Text("Take the tour") }
                        OutlinedButton(onClick = { onDone(false) }, modifier = Modifier.fillMaxWidth()) { Text("Start using Siren") }
                    }
                }
            }
            if (pager.currentPage < pages.size) Row(verticalAlignment = Alignment.CenterVertically) {
                if (pager.currentPage > 0) TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) { Text("Back") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) { Text("Next") }
            }
        }
    }
}

@Composable
private fun WelcomePage() {
    Text("Siren listens for the radio signals that police and emergency equipment, plate-reader cameras and trackers give off - body cameras, in-car routers, light bars, AirTags following you - and warns you when they're near.")
    Text("It only listens: it never connects to or interferes with anything. What it hears stays on this phone; nothing is sent anywhere unless you turn on an online feature (each is marked).", color = Muted)
    Text("The next few pages set up the essentials. Skip anything - it's all in Settings.", color = Muted)
}

@Composable
private fun PermissionsPage() {
    val context = LocalContext.current
    fun granted(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    var refresh by remember { mutableStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    refresh // re-read after an answer
    PermissionRow(
        "Location",
        "Android only gives apps Bluetooth and Wi-Fi scan results with location on, and the map and alerts need to know where you are.",
        granted(Manifest.permission.ACCESS_FINE_LOCATION),
    ) { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
    if (Build.VERSION.SDK_INT >= 31) PermissionRow(
        "Nearby devices",
        "To hear Bluetooth devices around you.",
        granted(Manifest.permission.BLUETOOTH_SCAN),
    ) {
        launcher.launch(
            buildList {
                add(Manifest.permission.BLUETOOTH_SCAN); add(Manifest.permission.BLUETOOTH_CONNECT)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }.toTypedArray(),
        )
    }
    if (Build.VERSION.SDK_INT >= 33) PermissionRow(
        "Notifications",
        "To warn you when something is detected while the screen is off or you're in another app.",
        granted(Manifest.permission.POST_NOTIFICATIONS),
    ) { launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS)) }
}

@Composable
private fun PermissionRow(title: String, why: String, granted: Boolean, ask: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(why, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            if (granted) Text("✓ Allowed", color = Good) else Button(onClick = ask) { Text("Allow") }
        }
    }
}

@Composable
private fun AlertsPage() {
    val context = LocalContext.current
    Text("Which alerts should notify you and make a sound? (They're always listed in the app either way.)", color = Muted)
    val groups = listOf(
        "Police equipment nearby, following you, police vehicles and radios" to listOf(AlertNotify.Kind.POLICE, AlertNotify.Kind.FOLLOWING, AlertNotify.Kind.POLICE_CAR, AlertNotify.Kind.RADIO),
        "A tracker (AirTag, Tile...) traveling with you" to listOf(AlertNotify.Kind.TRACKER),
        "Plate readers, Flock and surveillance sensors" to listOf(AlertNotify.Kind.SURVEILLANCE),
        "Speed and red-light cameras ahead" to listOf(AlertNotify.Kind.SPEED_CAMERA),
        "Fake Wi-Fi networks" to listOf(AlertNotify.Kind.FAKE_WIFI),
        "Camera glasses nearby" to listOf(AlertNotify.Kind.GLASSES),
        "Possible card skimmers" to listOf(AlertNotify.Kind.SKIMMER),
        "Traffic-stop and crash hotspots ahead" to listOf(AlertNotify.Kind.HOTSPOT, AlertNotify.Kind.CRASH_HOTSPOT),
        "Fire / EMS and fleet gear" to listOf(AlertNotify.Kind.OTHER),
    )
    for ((label, kinds) in groups) {
        var on by remember { mutableStateOf(kinds.all { AlertNotify.enabled(context, it) }) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            Switch(checked = on, onCheckedChange = { v -> on = v; kinds.forEach { AlertNotify.setEnabled(context, it, v); AlertNotify.setSound(context, it, v) } })
        }
    }
}

@Composable
private fun DownloadsPage(prefs: Prefs) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Text("All optional. Each shows its size; you can add or remove them later in Settings.", color = Muted)
    // The vector map (sharper street names).
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Map style", fontWeight = FontWeight.Bold)
            MapStylePicker()
        }
    }
    // The aircraft registry.
    var registry by remember { mutableStateOf(if (AircraftRegistry.installed(context)) "Installed" else null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("US aircraft registry (about 8 MB)", fontWeight = FontWeight.Bold)
            Text("Make, model and owner for police helicopters and planes, so their details work offline.", style = MaterialTheme.typography.bodySmall, color = Muted)
            when {
                progress != null -> LinearProgressIndicator(progress = { progress ?: 0f }, modifier = Modifier.fillMaxWidth())
                registry != null -> Text(registry!!)
                else -> OutlinedButton(onClick = {
                    progress = 0f
                    scope.launch {
                        registry = withContext(Dispatchers.IO) {
                            runCatching {
                                AircraftRegistry.download(context) { done, total -> if (total > 0) progress = done.toFloat() / total }
                                "Installed"
                            }.getOrElse { "Download failed - try again from Settings > Aircraft, drones & radio" }
                        }
                        progress = null
                    }
                }) { Text("Download") }
            }
        }
    }
    // Online lookups.
    OnlineSwitch("Known cameras", "Download plate-reader and speed cameras around you from OpenStreetMap (online).", prefs.knownCameras) { prefs.knownCameras = it }
    OnlineSwitch("Police and crash data", "Traffic-stop and crash hotspots from cities' open data where available (online).", prefs.policeData) { prefs.policeData = it }
    OnlineSwitch("Police aircraft", "Police helicopters and planes near you from a free community ADS-B feed (online).", prefs.airAircraft) { prefs.airAircraft = it }
}

@Composable
private fun OnlineSwitch(title: String, what: String, initial: Boolean, set: (Boolean) -> Unit) {
    var on by remember { mutableStateOf(initial) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(what, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Switch(checked = on, onCheckedChange = { on = it; set(it) })
    }
}

@Composable
private fun ReadingPage() {
    val context = LocalContext.current
    val scale by MapText.scale.collectAsStateWithLifecycle()
    Text("Bigger street and place names on the map - handy in the car or for tired eyes. The vector map keeps them sharp at any size.", color = Muted)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MapText.SIZES.forEach { (value, label) ->
            FilterChip(selected = scale == value, onClick = { MapText.set(context, value) }, label = { Text(label) })
        }
    }
}

@Composable
private fun ExtrasPage() {
    Text("Nothing to set up now - just so you know these exist:", color = Muted)
    Extra("Search together", "Hunt for one device with friends: everyone's readings combine on the map. Over Wi-Fi hotspot or MeshCore / Meshtastic radios. Start it from a device's details.")
    Extra("Car display", "Show Siren in your car's web browser (for example a Tesla) over the phone's hotspot. Settings > Scanning & car.")
    Extra("RTL-SDR dongle", "A small USB radio (~\$40) lets Siren hear police radios transmitting nearby and spot a car following you by its tire sensors. Settings > Aircraft, drones & radio.")
}

@Composable
private fun Extra(title: String, what: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(what, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private class TourCard(val title: String, val text: String, val image: Int?)

/** The tour: a few cards with pictures of the real screens. */
@Composable
fun TourScreen(onDone: () -> Unit) {
    val cards = listOf(
        TourCard(
            "The main screen", "Press Start to scan. When something is detected the big card turns red and says what it is and how close, " +
                "with Details and Mute right there. When all is quiet it's green: tap it for what's being scanned, Mark this moment and Watch this place.",
            R.drawable.tour_main,
        ),
        TourCard(
            "Matches, All, With me", "Matches: police gear, cameras and anything worth a look. All: every device around. " +
                "With me: devices that have stayed with you for miles - a tracker on your car would show up here.", R.drawable.tour_tabs,
        ),
        TourCard(
            "The map", "The Map tab shows the map and list together - drag the handle between them. A red bar on the map shows alerts. " +
                "Left: search a place, show everything, report a camera, search together. Right: turn the map, layers (map style, heatmap, drives), " +
                "full screen, follow you.", R.drawable.tour_map,
        ),
        TourCard(
            "A device's details", "Tap any device for what it is, how close, what it means and what you can do. " +
                "Beep as I get closer and Find its direction help you find it; Technical details has the address, signal and history.", R.drawable.tour_details,
        ),
        TourCard(
            "Air", "Drones nearby from their Remote ID, and police helicopters and planes with how far and how high. " +
                "Search & track flights follows any flight.", R.drawable.tour_air,
        ),
        TourCard(
            "Make it yours", "Settings > Appearance: Navy, Match wallpaper, Midnight for night driving, Daylight for bright sun, High contrast, " +
                "or Auto day / night. Turn the phone sideways while scanning for the big driving view.", R.drawable.tour_themes,
        ),
        TourCard(
            "And more", "History with search and filters, Search together with friends, a car display, and an optional radio dongle (Settings > Aircraft, drones & radio has a setup guide). " +
                "The full manual is in Settings > Data, AI & help, and this tour is there too.", null,
        ),
    )
    val pager = rememberPagerState { cards.size }
    val scope = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tour · ${pager.currentPage + 1} of ${cards.size}", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.weight(1f))
                TextButton(onClick = onDone) { Text("Close") }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.Top) { i ->
                val c = cards[i]
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(c.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(c.text)
                    c.image?.let {
                        val picture = painterResource(it)
                        val ratio = picture.intrinsicSize.let { s -> if (s.height > 0) s.width / s.height else 1f }
                        Image(
                            picture, contentDescription = "A picture of ${c.title.lowercase()}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).aspectRatio(ratio, matchHeightConstraintsFirst = true)
                                .align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp)),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (pager.currentPage > 0) TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) { Text("Back") }
                Spacer(Modifier.weight(1f))
                if (pager.currentPage < cards.size - 1) Button(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) { Text("Next") }
                else Button(onClick = onDone) { Text("Done") }
            }
        }
    }
}

/** The one-time card offering the tour to people who updated. */
@Composable
fun TourOffer(onTake: () -> Unit, onDismiss: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("New: a two-minute tour of Siren", fontWeight = FontWeight.Bold)
            Text("What's on each screen, the map buttons, finding a device. You can also find it later in Settings > Data, AI & help.", style = MaterialTheme.typography.bodySmall, color = Muted)
            Row {
                TextButton(onClick = onTake) { Text("Take the tour") }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onDismiss) { Text("No thanks") }
            }
        }
    }
}
