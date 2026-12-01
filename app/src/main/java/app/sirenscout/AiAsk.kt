package app.sirenscout

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Runs the on-device AI for Siren's helpers (and the background guesser), one request at a time:
 * the model handles one prompt at once and answers BUSY otherwise. Helpers only show while the AI
 * is switched on in a build that has it; the open-source edition never shows them.
 */
object AiAsk {
    private val lock = Mutex()

    fun available(context: Context) = AiEngine.AVAILABLE_IN_BUILD && Prefs(context).aiEnabled

    suspend fun generate(context: Context, prompt: String): String = lock.withLock { AiEngine.generate(context, prompt) }

    /** Plain words for what went wrong. */
    fun problem(e: Throwable): String = when ((e as? AiError)?.kind) {
        AiError.Kind.BUSY -> "The AI is busy. Try again in a moment."
        AiError.Kind.QUOTA -> "Android paused the AI for a while to save battery. Try again later."
        AiError.Kind.BACKGROUND -> "The AI only works while Siren is open on screen."
        AiError.Kind.UNAVAILABLE -> "The AI isn't ready on this phone (Settings > On-device AI)."
        else -> "The AI couldn't answer: ${e.message ?: "unknown error"}"
    }

    /** Tidies an answer for display: drops markdown the model likes to add. */
    fun clean(text: String) = text.trim().replace("**", "").replace(Regex("^\\s*[*•]\\s+", RegexOption.MULTILINE), "- ")
}

/**
 * Asks the AI and shows the answer, marked as a guess. [ask] builds the prompt (off the main
 * thread, so it may read the database) and returns null when there's nothing to ask about.
 */
@Composable
fun AiAnswerDialog(title: String, onDismiss: () -> Unit, empty: String = "Nothing to look at.", ask: suspend (Context) -> String?) {
    val context = LocalContext.current
    var answer by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            val prompt = withContext(Dispatchers.IO) { ask(context) }
            if (prompt == null) answer = empty
            else answer = AiAsk.clean(AiAsk.generate(context, prompt)).ifBlank { "The AI gave no answer." }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            failed = AiAsk.problem(e)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    failed != null -> Text(failed!!)
                    answer == null -> { Text("Thinking… (on this phone)"); LinearProgressIndicator() }
                    else -> {
                        Text(answer!!)
                        Text(
                            "${AiGuesser.MARK} Written by the on-device AI from what Siren recorded. It can be wrong.",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Summary of everything History holds between [from] and [to] (the scan just stopped, or what's shown). */
suspend fun historySummaryPrompt(context: Context, items: List<Detection>?, from: Long?, to: Long?): String? {
    val rows = items ?: History.between(context, from, to)
    if (rows.isEmpty()) return null
    val zone = java.time.ZoneId.systemDefault()
    val fmt = java.time.format.DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", java.util.Locale.US)
    fun t(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).format(fmt)
    val start = from ?: rows.minOf { it.firstSeen }
    val end = to ?: rows.maxOf { it.lastSeen }
    val facts = AiPrompts.historyFacts(rows, zone)
    return AiPrompts.historySummary(facts, rows.count { it.signature == null }, "${t(start)} to ${t(end)}")
}

/** Police calls and hotspots within [radiusM] of a point, from what Siren has downloaded. */
fun policeSummaryPrompt(lat: Double, lon: Double, area: String, radiusM: Double = 8_000.0): String? {
    fun dist(a: Double, b: Double) = Odometer.distanceM(lat, lon, a, b)
    val calls = PoliceData.live.value.values.flatten().filter { dist(it.lat, it.lon) <= radiusM }
    val spots = PoliceData.hotspots.value.values.flatten().filter { dist(it.lat, it.lon) <= radiusM }
    if (calls.isEmpty() && spots.isEmpty()) return null
    return AiPrompts.policeSummary(AiPrompts.policeFacts(calls, spots, ::dist), area)
}

/** Where the phone last was, for "near me" questions; null without a fix or permission. */
fun lastKnownLocation(context: Context): android.location.Location? = runCatching {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
    lm.getProviders(true).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
}.getOrNull()
