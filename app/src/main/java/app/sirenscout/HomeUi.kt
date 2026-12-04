package app.sirenscout

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Where the bottom bar is. */
enum class HomeSection { NEARBY, HISTORY, MAP, AIR, SETTINGS }

/** Nearby / History / Map / Air / Settings across the bottom, so nothing hides off the edge. */
@Composable
fun SirenBottomBar(selected: HomeSection, airCount: Int, onPick: (HomeSection) -> Unit) {
    val context = LocalContext.current
    remember { NewDots.load(context) }
    val newOnes by NewDots.unseen.collectAsStateWithLifecycle()
    NavigationBar(containerColor = SirenTheme.colors.navBg, tonalElevation = 0.dp) {
        val colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            unselectedIconColor = Muted, unselectedTextColor = Muted,
        )
        fun item(section: HomeSection, label: String, icon: ImageVector, badge: String? = null, dot: Boolean = false): @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
            NavigationBarItem(
                selected = selected == section, onClick = { onPick(section) }, colors = colors,
                icon = {
                    BadgedBox(badge = {
                        when {
                            badge != null -> Badge { Text(badge) }
                            dot -> Badge(containerColor = Color(0xFF4C8DFF))
                        }
                    }) { Icon(icon, contentDescription = null) }
                },
                label = { Text(label) },
            )
        }
        item(HomeSection.NEARBY, "Nearby", UiIcons.nearby)()
        item(HomeSection.HISTORY, "History", UiIcons.history)()
        item(HomeSection.MAP, "Map", UiIcons.map)()
        item(HomeSection.AIR, "Air", UiIcons.air, badge = airCount.takeIf { it > 0 }?.toString())()
        item(HomeSection.SETTINGS, "Settings", UiIcons.settings, dot = newOnes.isNotEmpty())()
    }
}

/** Matches / All / With me, as one switch. */
@Composable
fun NearbySwitch(options: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .then(SirenTheme.colors.panelBorder?.let { Modifier.border(1.dp, it, shape) } ?: Modifier).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, (label, on) ->
            Box(
                Modifier.weight(1f).height(40.dp)
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable(role = Role.Tab) { onPick(i) }
                    .semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else Muted,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private val PoliceRed = Color(0xFFB3262B)

/**
 * The big card at the top: green "All quiet", red "Police nearby", or the alert's own colour for
 * other alerts (camera glasses, plate readers). Readable at a glance from a dashboard mount.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusCard(
    active: List<Detection>,
    status: ScanStatus,
    nearby: Int,
    onDetails: (Detection) -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val lead = AlertHeadline.lead(active)
    val cars by PoliceCars.groups.collectAsStateWithLifecycle()
    val shape = RoundedCornerShape(20.dp)
    val x = SirenTheme.colors
    var showStatus by remember { mutableStateOf(false) }
    if (lead == null) {
        val on = status.running
        Column(
            Modifier.fillMaxWidth()
                .background(if (on) x.quietBg else MaterialTheme.colorScheme.surfaceContainer, shape)
                .border(if (x.panelBorder != null) 2.dp else 1.dp, if (on) x.quietBorder else (x.panelBorder ?: MaterialTheme.colorScheme.outlineVariant), shape)
                .clickable(enabled = on) { showStatus = !showStatus }
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(48.dp).background(if (on) x.quietIcon else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (on) UiIcons.check else UiIcons.pause, contentDescription = null, tint = if (on) x.quietTick else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (on) "All quiet" else "Not scanning", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (on) x.quietTitle else MaterialTheme.colorScheme.onSurface)
                    Text(
                        if (on) "Listening · $nearby device${if (nearby == 1) "" else "s"} around you" else "Press Start to listen for police and surveillance gear",
                        style = MaterialTheme.typography.bodyMedium, color = if (on) x.quietText else Muted,
                    )
                }
            }
            if (on) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    statusChips(status).forEach { chip ->
                        Text(chip, style = MaterialTheme.typography.labelLarge, color = x.quietChipText,
                            modifier = Modifier.background(x.quietChip, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                if (showStatus) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val style = MaterialTheme.typography.bodySmall
                    Text("Bluetooth LE: ${status.ble}", style = style, color = x.quietText)
                    Text("Bluetooth: ${status.classic}", style = style, color = x.quietText)
                    Text("Wi-Fi: ${status.wifi}", style = style, color = x.quietText)
                    Text("Radio: ${status.rf}", style = style, color = x.quietText)
                }
                extra()
            }
        }
        return
    }
    val emergency = AlertHeadline.isEmergency(lead.signature?.category)
    val bg = if (emergency) PoliceRed else lead.signature?.category.color()
    val fg = if (!emergency && lead.signature?.category in setOf(Category.FLEET, Category.SKIMMER, Category.SURVEILLANCE)) Color(0xFF111111) else Color.White
    Column(
        Modifier.fillMaxWidth().background(bg, shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).background(fg, CircleShape), contentAlignment = Alignment.Center) {
                Icon(UiIcons.warning, contentDescription = null, tint = bg, modifier = Modifier.size(26.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (emergency) (if (lead.signature?.category == Category.POLICE) "Police nearby" else "Emergency gear nearby")
                    else AlertHeadline.title(active).orEmpty(),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = fg,
                )
                Text("${rowTitle(lead, null)}${lead.name?.takeIf { lead.source != Source.RF }?.let { " ($it)" }.orEmpty()} · ${if (lead.source == Source.RF) lead.id else distanceText(lead)}",
                    style = MaterialTheme.typography.bodyMedium, color = fg.copy(alpha = 0.9f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        for (car in cars) {
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(UiIcons.car, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                Text("Possible police vehicle: ${car.label}", color = fg, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            }
        }
        AlertHeadline.others(active)?.let { Text(it, color = fg.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onDetails(lead) }, modifier = Modifier.weight(1f).height(44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = fg, contentColor = bg),
            ) { Text("Details", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { Snooze.muteDevice(lead.key) }, modifier = Modifier.weight(1f).height(44.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, fg.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = fg),
            ) { Text("Mute 30 min") }
        }
    }
}

/** Short words for what's running, for the quiet card ("Bluetooth on", "Wi-Fi scanning"). */
internal fun statusChips(s: ScanStatus): List<String> = buildList {
    fun ok(v: String) = v.isNotBlank() && !v.contains("off", true) && !v.contains("idle", true) && !v.contains("fail", true)
    if (ok(s.ble)) add("Bluetooth on") else add("Bluetooth: ${s.ble}")
    if (ok(s.wifi)) add("Wi-Fi on") else add("Wi-Fi: ${s.wifi}")
    // "Radio on" only once the dongle is really running; say so while it's coming up or missing.
    when {
        s.rf.startsWith("watching") -> add("Radio on")
        s.rf.startsWith("learning") -> add("Radio learning…")
        s.rf.contains("retrying") || s.rf.startsWith("connecting") || s.rf.contains("not connected") -> add("Radio: waiting for dongle")
    }
}

/** One device: an icon for its kind, a plain name and one line (how far, how long ago). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DeviceRow(d: Detection, now: Long, onClick: () -> Unit, onLongClick: () -> Unit) {
    val sig = d.signature
    val tint = sig?.category.color()
    val stale = now - d.lastSeen > Detections.ACTIVE_WINDOW_MS
    val shape = RoundedCornerShape(16.dp)
    val ai = AiGuesser.lookup(d)
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .then(SirenTheme.colors.panelBorder?.let { Modifier.border(1.dp, it, shape) } ?: Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Hide")
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(44.dp).background(tint.copy(alpha = 0.18f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(UiIcons.forDetection(d), contentDescription = null, tint = if (sig == null) Muted else tint, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                rowTitle(d, ai), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (stale) Muted else MaterialTheme.colorScheme.onSurface,
            )
            Text(rowSubtitle(d, now), style = MaterialTheme.typography.bodyMedium, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        rowChip(d)?.let { (label, strong) ->
            Text(
                label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                color = if (SirenTheme.colors.isLight) tint.copy(red = tint.red * 0.6f, green = tint.green * 0.6f, blue = tint.blue * 0.6f) else tint,
                modifier = Modifier.background(tint.copy(alpha = if (strong) 0.22f else 0.12f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
    }
}

/** The row's name: the match, else the broadcast name, else the AI's or the registry's guess, in plain words. */
internal fun rowTitle(d: Detection, ai: AiGuess?): String = when {
    d.signature != null -> d.signature.label.substringBefore(" (").substringBefore(" / ")
    d.isTesla -> TeslaKey.LABEL
    d.name != null -> d.name
    // What Siren itself knows (a kind of device, like "hidden Wi-Fi network") beats the AI's guess;
    // the AI's guess beats a bare maker name.
    d.guess != null && guessHasKind(d.guess) -> guessTitle(d.guess)
    ai != null && ai.category != "unknown" && !ai.label.contains("unknown", ignoreCase = true) -> ai.label
    d.guess != null -> guessTitle(d.guess)
    else -> unidentifiedTitle(d)
}

/** "Roku · hidden Wi-Fi network" -> "Hidden Wi-Fi network (Roku)"; a maker alone -> "Samsung device". */
internal fun guessTitle(guess: String): String {
    val g = guess.removeSuffix(" $GUESS_MARK").trim()
    val vendor = g.substringBefore(" · ", "").ifEmpty { null }
    val kind = g.substringAfter(" · ", "").ifEmpty { null }
    return when {
        vendor != null && kind != null -> "${capitalized(kind)} ($vendor)"
        Regex("[a-z]").containsMatchIn(g.take(1)) -> capitalized(g) // a kind ("hidden Wi-Fi network")
        else -> "${g.substringBefore(" (")} device"
    }
}

/** "hidden Wi-Fi network" -> "Hidden Wi-Fi network", but "iPhone" stays "iPhone". */
internal fun capitalized(s: String) = if (s.length > 1 && s[1].isUpperCase()) s else s.replaceFirstChar(Char::uppercase)

internal fun guessHasKind(guess: String) = guess.contains(" · ") || guess.firstOrNull()?.isLowerCase() == true

/** What to call something that says nothing about itself, by how it was heard. */
internal fun unidentifiedTitle(d: Detection): String = when (d.source) {
    Source.WIFI -> if (d.name == null) "Hidden Wi-Fi network" else "Wi-Fi network"
    Source.BLE -> "Bluetooth LE device"
    Source.BT_CLASSIC -> "Bluetooth device (no name)"
    Source.RF -> "Radio signal"
}

/** "About 80 ft · 2 min ago", plus "with you 3 mi" when it's been following. */
internal fun rowSubtitle(d: Detection, now: Long): String = listOfNotNull(
    // A match's own broadcast name tells similar gear apart ("Axon Signal" vs "Axon Body 3").
    d.name?.takeIf { d.signature != null && d.source != Source.RF },
    if (d.source == Source.RF) rfDetail(d) else distanceText(d).replaceFirstChar(Char::uppercase),
    friendlyAgo(now, d.lastSeen),
    d.withYou?.let { "with you ${formatWithYou(it)}" },
).joinToString(" · ")

/** For radio rows: the sensor ID or the frequency and strength, not the name again. */
internal fun rfDetail(d: Detection): String? = when {
    d.id.startsWith("Tire sensor ") -> "ID " + d.id.removePrefix("Tire sensor ") + " · 315 MHz"
    d.signature != null && d.name != null -> d.name // band hits: "801.2063 MHz · +36 dB"
    else -> d.id // a watched frequency
}

internal fun friendlyAgo(now: Long, time: Long): String {
    val s = ((now - time) / 1000).coerceAtLeast(0)
    return when {
        s < 30 -> "now"
        s < 90 -> "1 min ago"
        s < 3600 -> "${s / 60} min ago"
        s < 86_400 -> "${s / 3600} h ago"
        else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(time))
    }
}

/** The small label on the right: the alert kind, "Possible" for weak matches; none for ordinary devices. */
internal fun rowChip(d: Detection): Pair<String, Boolean>? {
    val sig = d.signature ?: return null
    if (sig.confidence == Confidence.LOW) return "Possible" to false
    return when (sig.category) {
        Category.POLICE -> "Police"
        Category.FIRE_EMS -> "Fire / EMS"
        Category.FLEET -> "Fleet"
        Category.RADIO -> "Radio"
        Category.SURVEILLANCE -> "Surveillance"
        Category.TRACKER -> "Tracker"
        Category.GLASSES -> "Glasses"
        Category.SKIMMER -> "Skimmer"
    } to true
}
