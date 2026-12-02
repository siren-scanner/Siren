package app.sirenscout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The driving view: what a dash-mounted phone shows sideways while scanning. One huge status card
 * (green quiet, red police, the alert's colour otherwise), the next thing nearby, and two big
 * buttons. Nothing to read closely while driving.
 */
@Composable
fun DriveScreen(
    active: List<Detection>,
    status: ScanStatus,
    nearby: Int,
    onMap: () -> Unit,
    onExit: () -> Unit,
    onStop: () -> Unit,
) {
    val lead = AlertHeadline.lead(active)
    val cars by PoliceCars.groups.collectAsStateWithLifecycle()
    val x = SirenTheme.colors
    val emergency = AlertHeadline.isEmergency(lead?.signature?.category)
    val bg = when {
        lead == null -> x.quietBg
        emergency -> Color(0xFFB3262B)
        else -> lead.signature?.category.color()
    }
    val fg = when {
        lead == null -> x.quietTitle
        !emergency && lead.signature?.category in setOf(Category.FLEET, Category.SKIMMER, Category.SURVEILLANCE) -> Color(0xFF111111)
        else -> Color.White
    }
    val big = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(
            Modifier.weight(1.5f).fillMaxHeight().background(bg, big)
                .then(if (lead == null) Modifier.border(2.dp, x.quietBorder, big) else Modifier).padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(if (lead == null) UiIcons.check else UiIcons.warning, contentDescription = null, tint = if (lead == null) x.quietIcon else fg, modifier = Modifier.size(44.dp))
                Text(
                    when {
                        lead == null -> if (status.running) "All quiet" else "Not scanning"
                        lead.signature?.category == Category.POLICE -> "Police nearby"
                        emergency -> "Emergency gear nearby"
                        else -> AlertHeadline.title(active).orEmpty()
                    },
                    fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 2,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (lead != null) {
                    Text(
                        "${rowTitle(lead, null)} · ${if (lead.source == Source.RF) lead.id else distanceText(lead)}",
                        fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    cars.firstOrNull()?.let { Text("Possible police vehicle beside you", fontSize = 20.sp, color = fg.copy(alpha = 0.9f)) }
                } else Text(
                    if (status.running) "Listening · $nearby devices around you" else "Press Start to listen",
                    fontSize = 22.sp, color = x.quietText,
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val next = active.filter { it !== lead }.maxByOrNull { it.rssi }
            Column(
                Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, big)
                    .then(x.panelBorder?.let { Modifier.border(2.dp, it, big) } ?: Modifier).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Text("Also nearby", fontSize = 16.sp, color = Muted, fontWeight = FontWeight.SemiBold)
                if (next != null) {
                    Text(rowTitle(next, null), fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(distanceText(next), fontSize = 20.sp, color = next.signature?.category.color())
                } else Text("Nothing else", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val buttonColors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
                Button(
                    onClick = { lead?.let { Snooze.muteDevice(it.key) } }, enabled = lead != null,
                    modifier = Modifier.weight(1f).height(72.dp), shape = RoundedCornerShape(20.dp), colors = buttonColors,
                ) { Text("Mute", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                Button(onClick = onMap, modifier = Modifier.weight(1f).height(72.dp), shape = RoundedCornerShape(20.dp), colors = buttonColors) {
                    Text("Map", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onExit) { Text("Normal view") }
                TextButton(onClick = onStop) { Text("Stop scanning", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
