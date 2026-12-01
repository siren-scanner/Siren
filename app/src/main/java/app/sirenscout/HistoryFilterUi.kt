package app.sirenscout

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.time.Instant
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * History's search: one box (with "Ask" when the on-device AI is on), a Filters button that opens
 * a panel with the time range, alert types and radio types, and the filters in use as chips you
 * can remove with a tap.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HistoryFilterBar(
    filter: HistoryFilter,
    shown: List<Detection>,
    source: Source?,
    onSource: (Source?) -> Unit,
    onChange: (HistoryFilter) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val ai = AiAsk.available(context)
    var panel by remember { mutableStateOf(false) }
    var customOpen by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var summarize by remember { mutableStateOf(false) }
    val count = (if (filter.range != HistoryRange.ANY) 1 else 0) + filter.kinds.size + (if (source != null) 1 else 0)

    fun ask() {
        val q = filter.query.trim().takeIf { it.isNotEmpty() && !busy } ?: return
        busy = true; note = null
        scope.launch {
            note = try {
                AiPrompts.parseHistoryQuery(AiAsk.generate(context, AiPrompts.historyQuery(q, System.currentTimeMillis())))
                    ?.let { onChange(it); "Filters set by the AI ${AiGuesser.MARK} - check them below." }
                    ?: "The AI couldn't turn that into filters. Try naming a time or a kind of gear."
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                AiAsk.problem(e)
            }
            busy = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = { onChange(filter.copy(query = it)) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                leadingIcon = { androidx.compose.material3.Icon(UiIcons.search, contentDescription = null, tint = Muted) },
                placeholder = { Text(if (ai) "Search or ask" else "Search") },
                trailingIcon = when {
                    ai && filter.query.isNotBlank() -> ({ TextButton(enabled = !busy, onClick = ::ask) { Text(if (busy) "…" else "Ask") } })
                    filter.query.isNotEmpty() -> ({ androidx.compose.material3.IconButton(onClick = { onChange(filter.copy(query = "")) }) {
                        androidx.compose.material3.Icon(UiIcons.close, contentDescription = "Clear search") } })
                    else -> null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { if (ai) ask() }),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
            )
            androidx.compose.material3.FilledTonalButton(onClick = { panel = true }, modifier = Modifier.height(56.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
                androidx.compose.material3.Icon(UiIcons.filter, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text(if (count > 0) "Filters · $count" else "Filters")
            }
        }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Muted) }
        if (count > 0 || filter.query.isNotBlank()) androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (filter.range != HistoryRange.ANY) RemovableChip(if (filter.range == HistoryRange.CUSTOM) customLabel(filter) else filter.range.label) {
                onChange(filter.copy(range = HistoryRange.ANY))
            }
            filter.kinds.forEach { k -> RemovableChip(k.label) { onChange(filter.copy(kinds = filter.kinds - k)) } }
            source?.let { RemovableChip(it.label) { onSource(null) } }
            TextButton(onClick = { onChange(HistoryFilter()); onSource(null) }) { Text("Clear all") }
        }
        if (ai && shown.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(UiIcons.sparkle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 6.dp))
            Text("On-device AI", style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.weight(1f))
            TextButton(onClick = { summarize = true }) { Text("Summarize these") }
        }
    }

    if (panel) androidx.compose.material3.ModalBottomSheet(onDismissRequest = { panel = false }) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Filters", style = MaterialTheme.typography.titleLarge)
            Text("When", style = MaterialTheme.typography.titleSmall)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryRange.entries.forEach { r ->
                    FilterChip(
                        selected = filter.range == r,
                        onClick = { if (r == HistoryRange.CUSTOM) customOpen = true else onChange(filter.copy(range = r)) },
                        label = { Text(if (r == HistoryRange.CUSTOM && filter.range == r) customLabel(filter) else r.label) },
                    )
                }
            }
            Text("Kind of alert", style = MaterialTheme.typography.titleSmall)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryKind.entries.forEach { k ->
                    FilterChip(
                        selected = k in filter.kinds,
                        onClick = { onChange(filter.copy(kinds = if (k in filter.kinds) filter.kinds - k else filter.kinds + k)) },
                        label = { Text(k.label) },
                    )
                }
            }
            Text("Heard on", style = MaterialTheme.typography.titleSmall)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Source.entries.forEach { src ->
                    FilterChip(selected = source == src, onClick = { onSource(if (source == src) null else src) }, label = { Text(src.label) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = { onChange(filter.copy(range = HistoryRange.ANY, kinds = emptySet())); onSource(null) },
                    modifier = Modifier.weight(1f)) { Text("Clear") }
                androidx.compose.material3.Button(onClick = { panel = false }, modifier = Modifier.weight(1f)) { Text("Show ${shown.size}") }
            }
        }
    }
    if (customOpen) CustomRangeDialog(filter, onDismiss = { customOpen = false }) { from, to ->
        customOpen = false
        onChange(filter.copy(range = HistoryRange.CUSTOM, customFrom = from, customTo = to))
    }
    if (summarize) AiAnswerDialog("Summary of ${shown.size} entries", onDismiss = { summarize = false }) { ctx ->
        historySummaryPrompt(ctx, shown, null, null)
    }
}

@Composable
private fun RemovableChip(label: String, onRemove: () -> Unit) {
    androidx.compose.material3.InputChip(
        selected = true, onClick = onRemove, label = { Text(label) },
        trailingIcon = { androidx.compose.material3.Icon(UiIcons.close, contentDescription = "Remove $label", modifier = Modifier.height(16.dp)) },
    )
}

private val chipFormat = DateTimeFormatter.ofPattern("MMM d h:mm a")

private fun customLabel(f: HistoryFilter): String {
    val zone = ZoneId.systemDefault()
    fun fmt(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(chipFormat)
    return when {
        f.customFrom != null && f.customTo != null -> "${fmt(f.customFrom)} – ${fmt(f.customTo)}"
        f.customFrom != null -> "Since ${fmt(f.customFrom)}"
        f.customTo != null -> "Until ${fmt(f.customTo)}"
        else -> "Custom"
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
/** Picks a from and to date and time ("today 3:00 PM to 3:30 PM"). */
@Composable
private fun CustomRangeDialog(filter: HistoryFilter, onDismiss: () -> Unit, onDone: (Long, Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val now = LocalDateTime.now()
    fun at(ms: Long?, fallback: LocalDateTime) = ms?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) } ?: fallback
    var from by remember { mutableStateOf(at(filter.customFrom, now.minusHours(1).withSecond(0).withNano(0))) }
    var to by remember { mutableStateOf(at(filter.customTo, now.withSecond(0).withNano(0))) }
    /** What's being picked: "fromDate", "fromTime", "toDate" or "toTime". */
    var picking by remember { mutableStateOf<String?>(null) }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEE MMM d") }
    val timeFmt = remember { DateTimeFormatter.ofPattern("h:mm a") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Time range") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("From", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = "fromDate" }) { Text(from.format(dayFmt)) }
                    OutlinedButton(onClick = { picking = "fromTime" }) { Text(from.format(timeFmt)) }
                }
                Text("To", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = "toDate" }) { Text(to.format(dayFmt)) }
                    OutlinedButton(onClick = { picking = "toTime" }) { Text(to.format(timeFmt)) }
                }
                if (to < from) Text("“To” is before “From”: they'll be swapped.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = from.atZone(zone).toInstant().toEpochMilli()
                val b = to.withSecond(59).atZone(zone).toInstant().toEpochMilli()
                onDone(minOf(a, b), maxOf(a, b))
            }) { Text("Show") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    when (val p = picking) {
        "fromDate", "toDate" -> {
            val current = if (p == "fromDate") from else to
            // The date picker works in UTC midnights.
            val state = androidx.compose.material3.rememberDatePickerState(
                initialSelectedDateMillis = current.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            )
            androidx.compose.material3.DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { ms ->
                            val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            if (p == "fromDate") from = LocalDateTime.of(d, from.toLocalTime()) else to = LocalDateTime.of(d, to.toLocalTime())
                        }
                        picking = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
            ) { androidx.compose.material3.DatePicker(state) }
        }
        "fromTime", "toTime" -> {
            val current = if (p == "fromTime") from else to
            val state = rememberTimePickerState(initialHour = current.hour, initialMinute = current.minute, is24Hour = false)
            AlertDialog(
                onDismissRequest = { picking = null },
                title = { Text(if (p == "fromTime") "From" else "To") },
                text = { TimePicker(state) },
                confirmButton = {
                    TextButton(onClick = {
                        val t = LocalTime.of(state.hour, state.minute)
                        if (p == "fromTime") from = LocalDateTime.of(from.toLocalDate(), t) else to = LocalDateTime.of(to.toLocalDate(), t)
                        picking = null
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
            )
        }
    }
}

