package app.sirenscout

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private const val METER_MIN_DBM = -100f
private const val METER_MAX_DBM = -35f
private const val GRAPH_WINDOW_MS = 120_000L

/**
 * Everything known about one detection, plus a live signal meter for walking toward it -
 * the screen stays on and the scanner runs at full speed while this is open.
 */
@Composable
fun DetailDialog(
    detection: Detection,
    running: Boolean,
    onHide: () -> Unit,
    onWatch: () -> Unit,
    onShowOnMap: (Detection) -> Unit,
    onClose: () -> Unit,
) {
    val items by Detections.items.collectAsStateWithLifecycle()
    val live = items[detection.key]
    val d = live ?: detection
    val sig = d.signature
    val now by produceWhileVisible(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(500)
        }
    }

    // Finder mode: fastest scanning and screen on while this is open.
    DisposableEffect(d.key) {
        Detections.finding.value = d.key
        onDispose { if (Detections.finding.value == d.key) Detections.finding.value = null }
    }
    val view = LocalView.current
    DisposableEffect(Unit) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }

    val samples = remember(items, d.key) { Detections.signal(d.key) }
    val recent = samples.filter { now - it.time < 4_000 }
    val smoothed = recent.map { it.rssi }.average().takeIf { recent.isNotEmpty() }?.roundToInt()
    val secondsSinceSeen = ((now - d.lastSeen) / 1000).coerceAtLeast(0)
    val trend = trend(samples, now)
    val canMeter = live != null && running && d.source != Source.RF

    var beep by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var feedback by remember { mutableStateOf(Prefs(context).finderFeedback) }
    // This hunt: strongest reading so far, "warmer" moments and "you passed it".
    val hunt = remember(d.key) { FinderHunt() }
    var warmerAt by remember(d.key) { mutableStateOf(0L) }
    LaunchedEffect(samples) {
        var warmer = false
        for (s in samples) if (hunt.add(s)) warmer = true
        if (warmer) {
            warmerAt = System.currentTimeMillis()
            if (beep && canMeter) FinderFeedback.warmer(context, feedback)
        }
    }
    val passedMs = hunt.passedFor(now)
    // Beeps follow the newest reading (not a 4-second average) and stop when it isn't being heard.
    BeepWhileFinding(enabled = beep && canMeter, rssi = hunt.fresh(now), feedback = feedback)

    FullScreenPage(onDismiss = onClose) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.padding(start = 4.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.IconButton(onClick = onClose) {
                        androidx.compose.material3.Icon(UiIcons.back, contentDescription = "Back")
                    }
                    Text("Details", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // --- What it is, at a glance ---
                    DetailHero(d)
                    // --- Live signal ---
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when {
                                d.source == Source.RF -> Text("Radio carrier at ${d.id} - ${d.name}")
                                !running -> Text(
                                    "Last heard ${friendlyAgo(now, d.lastSeen)} · closest " + proximity(d.bestRssi, d.source, WifiBands.mhz(d.id)) +
                                        ". Press Start to follow it live.",
                                )
                                live == null -> Text("Not in range right now. Last seen ${ago(now, d.lastSeen)}.")
                                else -> {
                                    val shown = smoothed ?: d.rssi
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            "$shown",
                                            fontSize = 64.sp, fontWeight = FontWeight.Bold,
                                            color = if (secondsSinceSeen > 5) Muted else Color.Unspecified,
                                        )
                                        Text(" dBm", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
                                        Spacer(Modifier.weight(1f))
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(liveDistance(d, shown), style = MaterialTheme.typography.titleMedium)
                                            when {
                                                now - warmerAt < 3_000 -> Text("Warmer! Strongest yet", color = Good, fontWeight = FontWeight.Bold)
                                                else -> trend?.let { Text(it, color = if (it.startsWith("Getting stronger")) Good else Warn) }
                                            }
                                        }
                                    }
                                    LinearProgressIndicator(
                                        progress = { ((shown - METER_MIN_DBM) / (METER_MAX_DBM - METER_MIN_DBM)).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(10.dp),
                                        color = sig?.category.color(),
                                    )
                                    Text(
                                        if (secondsSinceSeen > 5) "Not heard for ${secondsSinceSeen}s - move around slowly"
                                        else "Live · closer to 0 means closer to you",
                                        style = MaterialTheme.typography.bodySmall, color = Muted,
                                    )
                                    passedMs?.let { ms ->
                                        Text(
                                            "You may have passed it: it was strongest ${ms / 1000} s ago (${hunt.best} dBm). Go back the way you came, slowly.",
                                            color = Warn, style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    SignalGraph(samples, now, sig?.category.color())
                                }
                            }
                            if (canMeter) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Beep as I get closer")
                                        Text("Like a Geiger counter - faster means closer, a chirp when it's the strongest yet.", style = MaterialTheme.typography.bodySmall, color = Muted)
                                    }
                                    Switch(checked = beep, onCheckedChange = { beep = it })
                                }
                                if (beep) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("Beeps", "Vibrate", "Both").forEachIndexed { i, label ->
                                        androidx.compose.material3.FilterChip(
                                            selected = feedback == i,
                                            onClick = { feedback = i; Prefs(context).finderFeedback = i },
                                            label = { Text(label) },
                                        )
                                    }
                                }
                                var sweeping by remember { mutableStateOf(false) }
                                OutlinedButton(onClick = { sweeping = true }) { Text("Find its direction (chest sweep)…") }
                                if (sweeping) ChestSweepDialog(d) { sweeping = false }
                            }
                        }
                    }

                    if (sig?.category == Category.TRACKER) {
                        Text(
                            "To find it: hold the phone out and move slowly, pausing a few seconds at each spot. " +
                                "On a car, check wheel wells, bumpers, under the seats, the trunk lining, and the OBD port under the dashboard. " +
                                "In a bag, check pockets and the lining.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    // --- What this is, in plain words ---
                    DetailExplanation(d)
                    if (d.source != Source.RF && AiAsk.available(androidx.compose.ui.platform.LocalContext.current)) {
                        var explain by remember { mutableStateOf(false) }
                        OutlinedButton(onClick = { explain = true }, modifier = Modifier.fillMaxWidth()) { Text("What is this? (on-device AI)") }
                        if (explain) AiAnswerDialog("What is this?", onDismiss = { explain = false }) {
                            AiPrompts.explainDevice(d, AiGuesser.lookup(d)?.let { g -> "${g.label} (${g.category}, ${g.confidence} confidence)" })
                        }
                    }
                    // --- What you can do ---
                    var together by remember { mutableStateOf(false) }
                    val mapTarget = Detections.estimate(d)?.let { e -> d.copy(lat = e.lat, lon = e.lon) } ?: d.takeIf { it.lat != null && it.lon != null }
                    DetailActions(
                        onMap = mapTarget?.let { t -> { onShowOnMap(t) } },
                        onWatch = onWatch.takeIf { d.source != Source.RF },
                        onHide = onHide,
                        onTogether = { together = true }.takeIf { d.source != Source.RF },
                    )
                    if (together) SearchTogetherDialog(d) { together = false }
                    // --- Technical details, folded away ---
                    var technical by rememberSaveable { mutableStateOf(false) }
                    TechnicalHeader(technical) { technical = !technical }
                    if (technical) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                    Info("What it is", sig?.label ?: "No signature match")
                    d.reason?.let { Info("Why it matched", it) }
                    VehicleRouters.quietReason(androidx.compose.ui.platform.LocalContext.current, d, Detections.items.value.values, System.currentTimeMillis())?.let { Info("Alerts", it) }
                    sig?.let { Info("Category", "${it.category.label} · ${it.confidence.name.lowercase(Locale.US)} confidence") }
                    d.name?.let { Info("Broadcast name", it) }
                    when {
                        d.isDrone -> Info("Identified", "${RemoteId.LABEL} - its position, height and operator are in the Air tab")
                        d.isJokeName -> Info("Identified", "${d.guess} - a home router named as a joke. Anyone can name their Wi-Fi anything; real police or surveillance gear doesn't announce itself.")
                        d.isTesla -> {}
                        else -> d.guess?.let { Info("Guess", "$it $GUESS_MARK") }
                    }
                    AiGuesser.lookup(d)?.let { ai ->
                        Info("On-device AI's guess", "${ai.label} ${AiGuesser.MARK} · ${ai.category.replace('_', ' ')}, ${ai.confidence} confidence")
                        Info("AI's reasoning", ai.why)
                    }
                    AiSecondOpinion.opinion(sig, d.name)?.let { o ->
                        Info("AI's second opinion", "Looks like a ${o.verdict.name.lowercase()}'s ${AiGuesser.MARK}: ${o.why}" +
                            if (o.verdict == AiPrompts.Verdict.BUSINESS || o.verdict == AiPrompts.Verdict.HOME) " - no alerts unless police or fire / EMS gear is also nearby" else "")
                    }
                    d.adSummary?.let { Info("What it advertises", it) }
                    Info("Heard on", d.source.label + (WifiBands.band(d.id)?.takeIf { d.source == Source.WIFI }?.let { ", $it band" } ?: ""))
                    Info(if (d.source == Source.RF) "Frequency" else "Address", d.id)
                    if (d.previousIds.isNotEmpty()) {
                        Info("Earlier addresses", d.previousIds.joinToString(", ") + " (it switched addresses; Siren kept following it)")
                    }
                    Info("First seen", time.format(Date(d.firstSeen)))
                    Info("Last seen", "${time.format(Date(d.lastSeen))} (${ago(now, d.lastSeen)})")
                    Info("Times picked up", "${d.count}")
                    d.withYou?.let { Info("Traveling with you", "With you ${formatWithYou(it)} so far, in one stretch") }
                    if (d.source != Source.RF) Info("Strongest signal", "${d.bestRssi} dBm (${proximity(d.bestRssi, d.source, WifiBands.mhz(d.id))})")
                    Detections.estimate(d)?.let { e ->
                        Info(
                            "Estimated location",
                            "%.5f, %.5f (±%s, from %d readings)".format(Locale.US, e.lat, e.lon, formatShortDistance(e.radiusM), e.readings),
                            action = "Show on map",
                        ) { onShowOnMap(d.copy(lat = e.lat, lon = e.lon)) }
                    }
                    if (d.lat != null && d.lon != null) {
                        Info("Where it was strongest", "%.5f, %.5f".format(Locale.US, d.lat, d.lon), action = "Show on map") {
                            onShowOnMap(d)
                        }
                    }
                    SeenBefore(d, onShowOnMap)
                    }
                }
            }
        }
    }
}

@Composable
private fun Info(label: String, value: String, action: String? = null, onClick: (() -> Unit)? = null) {
    val link = MaterialTheme.colorScheme.primary
    Column(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            color = if (onClick != null) link else Color.Unspecified,
            textDecoration = if (onClick != null) TextDecoration.Underline else null,
        )
        if (action != null) Text("$action ›", style = MaterialTheme.typography.labelMedium, color = link)
    }
}

/** Compares the last 5 seconds with the 5 before that; signal readings are too noisy for less. */
private fun trend(samples: List<Detections.Sample>, now: Long): String? {
    val newer = samples.filter { now - it.time < 5_000 }.map { it.rssi }
    val older = samples.filter { now - it.time in 5_000 until 10_000 }.map { it.rssi }
    if (newer.size < 2 || older.size < 2) return null
    val change = newer.average() - older.average()
    return when {
        change >= 3 -> "Getting stronger ▲"
        change <= -3 -> "Getting weaker ▼"
        else -> "Holding steady"
    }
}

/** The last two minutes of readings, newest on the right. */
@Composable
private fun SignalGraph(samples: List<Detections.Sample>, now: Long, color: Color) {
    val points = samples.filter { now - it.time < GRAPH_WINDOW_MS }
    val gridColor = Muted.copy(alpha = 0.3f)
    Canvas(Modifier.fillMaxWidth().height(80.dp)) {
        val grid = gridColor
        for (i in 0..2) {
            val y = size.height * i / 2
            drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        }
        if (points.size < 2) return@Canvas
        val path = Path()
        points.forEachIndexed { i, s ->
            val x = size.width * (1f - (now - s.time).toFloat() / GRAPH_WINDOW_MS)
            val level = ((s.rssi - METER_MIN_DBM) / (METER_MAX_DBM - METER_MIN_DBM)).coerceIn(0f, 1f)
            val y = size.height * (1f - level)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 4f, cap = StrokeCap.Round))
    }
    Text("Last 2 minutes", style = MaterialTheme.typography.bodySmall, color = Muted)
}

/**
 * Short beeps and/or taps, faster the stronger the newest reading: about every 1.5 s when far,
 * 8 a second when very close; silent while the device isn't being heard.
 */
@Composable
private fun BeepWhileFinding(enabled: Boolean, rssi: Int?, feedback: Int) {
    val latest by rememberUpdatedState(rssi)
    val mode by rememberUpdatedState(feedback)
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()
        try {
            while (true) {
                val r = latest
                if (r == null) { delay(250); continue }
                val level = ((r - METER_MIN_DBM) / (METER_MAX_DBM - METER_MIN_DBM)).coerceIn(0f, 1f)
                if (mode != FinderFeedback.VIBRATE) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 60)
                if (mode != FinderFeedback.BEEPS) FinderFeedback.tap(context, level)
                delay((1500 - level * 1380).toLong())
            }
        } finally {
            tone?.release()
        }
    }
}

/**
 * The live meter's distance: this band's latest reading, and for a router on several bands the
 * others' too, so it matches the card.
 */
private fun liveDistance(d: Detection, rssi: Int): String {
    if (rssi >= 0) return "distance unknown"
    val mine = estimateMeters(rssi, d.source, WifiBands.mhz(d.id))
    val others = WifiBands.siblings(d, Detections.items.value.values)
        .filter { it.key != d.key && it.rssi < 0 }
        .map { estimateMeters(it.rssi, it.source, WifiBands.mhz(it.id)) }
    return roughDistance((others + mine).min())
}

/** Every other time this same device was seen, from the history: when, how long, how strong, and where. */
@Composable
private fun SeenBefore(d: Detection, onShowOnMap: (Detection) -> Unit) {
    if (d.source == Source.RF) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val changes by History.changes.collectAsStateWithLifecycle()
    val past by androidx.compose.runtime.produceState<List<Detection>?>(null, d.key, changes) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { History.encountersOf(context, d.source, d.id) }.getOrDefault(emptyList())
        }.filter { it.uid != d.uid }
    }
    val list = past ?: return
    var showAll by remember { mutableStateOf(false) }
    Text("Seen before", style = MaterialTheme.typography.labelMedium, color = Muted)
    if (list.isEmpty()) {
        Text("Not seen at any other time.", style = MaterialTheme.typography.bodyMedium)
    } else {
        val days = list.map { java.time.Instant.ofEpochMilli(it.firstSeen).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }.toSet().size
        Text(
            "${list.size} other time${if (list.size == 1) "" else "s"}, on $days day${if (days == 1) "" else "s"}",
            style = MaterialTheme.typography.bodyMedium,
        )
        val fmtDay = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
        val fmtTime = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT)
        (if (showAll) list else list.take(8)).forEach { e ->
            val minutes = (e.lastSeen - e.firstSeen) / 60_000
            val line = "${fmtDay.format(Date(e.firstSeen))}, ${fmtTime.format(Date(e.firstSeen))}" +
                (if (minutes >= 1) "-${fmtTime.format(Date(e.lastSeen))} ($minutes min)" else "") +
                " · ${e.count}× · best ${e.bestRssi} dBm"
            val place = e.estimate?.let { it.lat to it.lon } ?: e.lat?.let { lat -> e.lon?.let { lon -> lat to lon } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(line, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                if (place != null) TextButton(onClick = { onShowOnMap(e.copy(lat = place.first, lon = place.second)) }) { Text("Map") }
            }
        }
        if (list.size > 8 && !showAll) TextButton(onClick = { showAll = true }) { Text("Show all ${list.size}") }
    }
    if (d.signature?.category == Category.TRACKER) {
        Text(
            "AirTags and other Find My or Find Hub tags change their address about once a day, so only the same day's " +
                "sightings can be linked; a tag seen on other days shows as a new one.",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
    } else if (d.source == Source.BLE) {
        Text(
            "Many Bluetooth devices change their address every few minutes, so this only links sightings while the address stayed the same.",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
    }
}

/** Icon, plain name, kind and how sure. */
@Composable
private fun DetailHero(d: Detection) {
    val sig = d.signature
    val tint = sig?.category.color()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(60.dp).background(tint.copy(alpha = 0.18f), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(UiIcons.forDetection(d), contentDescription = null, tint = if (sig == null) Muted else tint, modifier = Modifier.size(30.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(rowTitle(d, AiGuesser.lookup(d)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowChip(d)?.let { (label, _) -> DetailChip(label, tint.copy(alpha = 0.22f)) }
                sig?.let { DetailChip(when (it.confidence) { Confidence.HIGH -> "Very likely"; Confidence.MEDIUM -> "Likely"; Confidence.LOW -> "Possible" }, MaterialTheme.colorScheme.surfaceContainerHigh) }
                if (sig == null) DetailChip("No match", MaterialTheme.colorScheme.surfaceContainerHigh)
            }
        }
    }
}

@Composable
private fun DetailChip(text: String, bg: Color) {
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.background(bg, androidx.compose.foundation.shape.RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 4.dp))
}

/** "What this is": the signature's note, else what Siren or the AI could tell, in a sentence or two. */
@Composable
private fun DetailExplanation(d: Detection) {
    val sig = d.signature
    val ai = AiGuesser.lookup(d)
    val text = when {
        sig != null && sig.note.isNotEmpty() -> sig.note
        sig != null -> "Matched as ${sig.label.lowercase(Locale.US)} (${sig.category.label.lowercase(Locale.US)})."
        d.isDrone -> "${RemoteId.LABEL}: its position, height and operator are in the Air tab."
        d.isJokeName -> "A home router named as a joke. Anyone can name their Wi-Fi anything; real police or surveillance gear doesn't announce itself."
        ai != null && ai.category != "unknown" -> "Probably ${ai.label.lowercase(Locale.US)} ${AiGuesser.MARK}: ${ai.why}"
        d.guess != null -> "Not police or surveillance gear Siren knows. Made by ${d.guess.substringBefore(" (").substringBefore(" · ")}, as far as the registries tell."
        else -> "Not police or surveillance gear Siren knows, and it doesn't say who made it."
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("What this is", style = MaterialTheme.typography.labelLarge, color = Muted)
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The four things you can do, in one place. */
@Composable
private fun DetailActions(onMap: (() -> Unit)?, onWatch: (() -> Unit)?, onHide: () -> Unit, onTogether: (() -> Unit)?) {
    val buttons = listOfNotNull(
        onMap?.let { Triple("Show on map", it, true) },
        onWatch?.let { Triple("Watch for this", it, false) },
        Triple("Hide", onHide, false),
        onTogether?.let { Triple("Search together", it, false) },
    )
    buttons.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (label, action, primary) ->
                if (primary) androidx.compose.material3.Button(onClick = action, modifier = Modifier.weight(1f).height(48.dp)) { Text(label) }
                else OutlinedButton(onClick = action, modifier = Modifier.weight(1f).height(48.dp)) { Text(label) }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun TechnicalHeader(open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Technical details", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(if (open) "Hide" else "Address, signal, history", style = MaterialTheme.typography.bodySmall, color = Muted)
        androidx.compose.material3.Icon(if (open) UiIcons.chevronDown else UiIcons.chevronRight, contentDescription = null, tint = Muted)
    }
}
