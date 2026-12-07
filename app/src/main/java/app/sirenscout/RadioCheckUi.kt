package app.sirenscout

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Date

/** The radio settings the check-up looks at. */
fun radioCheckSettings(context: Context): RadioCheck.Settings {
    val prefs = Prefs(context)
    return RadioCheck.Settings(
        radioOn = AutoTune.rfEnabled(context, prefs) || RadioStats.sweeps.get() > 0,
        bandsOn = prefs.bands().isNotEmpty(),
        tiresOn = prefs.tireSensors,
        thresholdDb = prefs.bandThresholdDb,
    )
}

fun radioFindings(context: Context) = RadioCheck.findings(RadioStats.snapshot(), radioCheckSettings(context))

/**
 * A short, private problem report for the developer: version, phone, settings that matter, what the
 * checks found, radio counters, recent log lines and the last crash. No places, no device IDs or
 * network names (addresses are cut to the maker prefix).
 */
object ProblemReport {
    fun build(context: Context): String = Redact.text(buildString {
        val prefs = Prefs(context)
        val set = radioCheckSettings(context)
        val stats = RadioStats.snapshot()
        appendLine("Siren problem report")
        appendLine("Version ${appVersion(context)} (${BuildConfig.FLAVOR}) · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL} · ${Date()}")
        appendLine("Settings: auto-optimize ${prefs.autoOptimize}, auto Wi-Fi ${prefs.autoWifi}, AI ${prefs.aiEnabled && AiEngine.AVAILABLE_IN_BUILD}")
        ScanHealth.summary(System.currentTimeMillis())?.let { appendLine("Scan health: $it") }
        appendLine()
        appendLine("Checks:")
        RadioCheck.findings(stats, set).forEach { appendLine("- [${it.level}] ${it.title}: ${it.detail}") }
        appendLine()
        append(RadioCheck.text(stats, set))
        val counts = Detections.items.value.values.groupingBy { it.signature?.category?.name ?: "UNMATCHED" }.eachCount()
        appendLine("Live list: " + counts.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" })
        CrashReports.reports(context).firstOrNull()?.let { f ->
            appendLine()
            appendLine("Last crash (${Date(f.lastModified())}):")
            f.readLines().take(30).forEach { appendLine(it) }
        }
        appendLine()
        appendLine("Radio diary (last 3 days, newest last):")
        RadioDiary.init(context)
        appendLine(RadioDiary.forReport(5_000).ifEmpty { "(empty)" })
        appendLine()
        appendLine("Recent log:")
        // Repeated lines (a status retried every few seconds) collapsed to one.
        AppLog.snapshot().takeLast(60).fold(mutableListOf<Pair<String, Int>>()) { acc, l ->
            val body = l.substringAfter(' ')
            if (acc.isNotEmpty() && acc.last().first.substringAfter(' ') == body) acc[acc.size - 1] = acc.last().first to acc.last().second + 1 else acc += l to 1
            acc
        }.takeLast(30).forEach { (l, n) -> appendLine(if (n > 1) "$l (x$n)" else l) }
    }).take(14_000)

    fun send(context: Context) = CrashReports.share(context, "Siren problem report", build(context))
}

/**
 * Radio check-up: the rules' findings, each with a one-tap fix where there is one, the AI's plain
 * words on top when the AI is on, and a nudge to send a report when something looks like a bug.
 */
@Composable
fun RadioCheckDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val findings = remember(version) { radioFindings(context) }
    var guide by remember { mutableStateOf(false) }
    var applied by remember { mutableStateOf<String?>(null) }
    var ai by remember { mutableStateOf<String?>(null) }
    val useAi = remember { AiAsk.available(context) }
    if (useAi) LaunchedEffect(Unit) {
        ai = runCatching {
            AiAsk.clean(AiAsk.generate(context, checkupPrompt(RadioCheck.text(RadioStats.snapshot(), radioCheckSettings(context)), findings)))
        }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else AiAsk.problem(it) }
    }
    if (guide) SdrGuideDialog(onClose = { guide = false })
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Radio check-up") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (useAi) {
                    if (ai == null) { Text("The AI is looking it over… (on this phone)"); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    else {
                        Text(ai!!)
                        Text("(AI) Written by the on-device AI from Siren's checks. It can be wrong.", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
                findings.forEach { f ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            when (f.level) { RadioCheck.Level.BUG -> "Looks like a bug: "; RadioCheck.Level.SUGGEST -> "Suggestion: "; else -> "" } + f.title,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(f.detail, style = MaterialTheme.typography.bodySmall)
                        when (f.fix) {
                            RadioCheck.Fix.THRESHOLD_15 -> TextButton(onClick = {
                                Prefs(context).bandThresholdDb = RadioCheck.RECOMMENDED_DB
                                applied = "Done: alert line set to 15 dB. The radio uses it from its next sweep."
                                version++
                            }) { Text("Apply: set it to 15 dB") }
                            RadioCheck.Fix.SETUP_GUIDE -> TextButton(onClick = { guide = true }) { Text("Open the setup guide") }
                            null -> {}
                        }
                    }
                }
                applied?.let { Text(it, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
                if (findings.isEmpty()) Text("Nothing to check yet: start scanning with the radio on.")
                if (RadioCheck.wantsReport(findings)) {
                    Text("This looks like a Siren bug. Sending a problem report helps get it fixed.", fontWeight = FontWeight.SemiBold)
                    Button(onClick = { ProblemReport.send(context) }) { Text("Send problem report") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

private fun checkupPrompt(stats: String, findings: List<RadioCheck.Finding>) = """
You help a driver use Siren, an app that warns about nearby police gear, with an RTL-SDR radio dongle.
Siren's own checks found the following. In 2 to 4 short plain sentences, tell the driver what it means
and what to do. Only use these facts; don't invent numbers or settings. No lists, no markdown.

Radio counters:
$stats
Checks:
${findings.joinToString("\n") { "- ${it.level}: ${it.title}. ${it.detail}" }}
""".trimIndent()

/**
 * "Ask Siren": quick questions answered by the on-device AI from a short fact sheet plus the
 * phone's own settings and radio counters. Free and offline; only in builds with the AI.
 */
@Composable
fun AskSirenDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Ask Siren") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Quick questions about Siren, answered by the AI on this phone.", style = MaterialTheme.typography.bodySmall, color = Muted)
                OutlinedTextField(question, { question = it }, label = { Text("e.g. What does handset mean?") }, modifier = Modifier.fillMaxWidth())
                Button(enabled = question.isNotBlank() && !busy, onClick = {
                    busy = true
                    answer = null
                    scope.launch {
                        answer = runCatching { AiAsk.clean(AiAsk.generate(context, askPrompt(context, question))) }
                            .getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else AiAsk.problem(it) }
                        busy = false
                    }
                }) { Text("Ask") }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                answer?.let {
                    Text(it)
                    Text("(AI) It can be wrong. If something seems broken, use Send problem report.", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

private fun askPrompt(context: Context, question: String) = """
You are Siren's built-in helper, running on the phone. You can help with:
- what an alert or a device in the list means, and how worried to be
- setting up the radio dongle and antenna, and tire sensors
- which setting to change for a problem (false alerts, battery, sounds)
- reading the phone's current radio state below
- when to send a problem report to the developer
If asked what you can help with, list those briefly with an example question.
Answer from the facts and the phone's state below; if they don't cover it, say so and suggest
Settings > Help & diagnostics > Send problem report. 2 to 5 short plain sentences, no markdown.

Facts:
$SIREN_FACTS

This phone right now:
${RadioCheck.text(RadioStats.snapshot(), radioCheckSettings(context))}
Checks: ${radioFindings(context).joinToString("; ") { it.title }.ifEmpty { "none" }}
Nearby matches now: ${currentMatches()}

Question: ${question.take(300)}
""".trimIndent()

/** What's in Matches right now, by kind only (no device IDs or places), for the helper's context. */
private fun currentMatches(): String {
    val now = System.currentTimeMillis()
    return Detections.items.value.values
        .filter { it.signature != null && now - it.lastSeen < 10 * 60_000 }
        .sortedByDescending { it.lastSeen }
        .take(8)
        .joinToString("; ") { d ->
            "${d.signature!!.label} (${d.signature.confidence.name.lowercase()} confidence, ${(now - d.lastSeen) / 60_000} min ago" +
                (if (d.source == Source.RF) ", ${d.name.orEmpty()}" else "") + ")"
        }
        .ifEmpty { "none" }
}

private const val SIREN_FACTS = """
- Siren listens for police and emergency gear by Bluetooth and Wi-Fi (body cameras like Axon and Motorola/WatchGuard, in-car routers like Cradlepoint, radios), plate-reader cameras like Flock, drones' Remote ID and aircraft. It doesn't decode or play any radio audio.
- Matches are known police or surveillance gear; All is everything nearby; With me is devices that keep turning up with you while you move. Hold a row to hide it.
- Confidence: high means the device type is certain; low (for example Cradlepoint routers) means the same gear is also used by businesses, buses and trucks.
- Radio dongle (RTL-SDR): plug it into the phone's USB-C port; Siren starts its own driver. It watches the 700 and 800 MHz public-safety bands for a channel that suddenly gets much stronger, meaning a radio transmitting close by.
- The radio first learns each channel's usual level for about a minute ("Radio learning"). Then "Radio on". "Waiting for dongle" means it isn't connected.
- Alert line: how far above the usual level counts (Settings > Radio). 15 dB is recommended; lower causes false alerts. It has nothing to do with tire sensors.
- Channels lit for minutes on end are ignored as interference. Electrical noise from chargers, cables or rear-window heater lines can lift many channels at once; keep the antenna away from them.
- Antenna: for police radio set each dipole arm to 8.8 cm (3.5 in); for aircraft (ADS-B, 1090 MHz) 6.9 cm (2.7 in); for tire sensors 22.6 cm (8.9 in); a wideband scanner antenna covers all three. Mount it upright, high, ideally outside or on clear glass. Settings > Radio > Setup guide has diagrams.
- Tire sensors (315 MHz) let Siren spot the same car following you. Siren decodes the common makes exactly (Ford, Toyota, Schrader for GM / Chrysler / Subaru / Nissan / BMW, Hyundai / Kia, Citroen / Peugeot) and can show their pressure. Other cars' sensors only transmit while driving, about once a minute, so it takes several minutes in traffic. Teslas from 2021 on and some newer cars use Bluetooth tire sensors that don't show on 315 MHz.
- Battery: the dongle draws a lot of power. Parked on battery, Siren sweeps more lightly and skips tire sensors. Phones can't charge through the port the dongle uses; use wireless charging or a charge-through OTG adapter.
- Only one app can use the dongle at a time.
- A radio hit marked "handset" had the on/off time-slot rhythm of a handheld or car radio (DMR, P25 Phase 2), not a tower. "Closer" / "moving away" compare it with the last hit on that band.
- FirstNet cellular (optional band, 788-798 MHz) spots a modem or phone on the public-safety LTE network close by; AT&T phones can use it too.
- Watched frequencies can have names ("154.4300 County fire"); "Never report these ranges" hides a nearby business or utility system.
- Radio check-up (Settings > Radio) shows what the radio did and suggests settings. Send problem report (Settings > Help & diagnostics) makes a short private report for the developer.
"""
