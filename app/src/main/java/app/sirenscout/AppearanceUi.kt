package app.sirenscout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Settings > Appearance: a tile per theme, with a small preview of its colours. */
@Composable
fun AppearanceSettings() {
    val context = LocalContext.current
    var picked by remember { mutableStateOf(Prefs(context).theme) }
    Text(
        "Pick how Siren looks. Alert colours stay the same in every theme: red is police, amber other alerts.",
        style = MaterialTheme.typography.bodySmall, color = Muted,
    )
    ThemeChoice.entries.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            pair.forEach { t ->
                ThemeTile(t, t == picked, Modifier.weight(1f)) { picked = t; Prefs(context).theme = t }
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
    Text(picked.note, style = MaterialTheme.typography.bodySmall, color = Muted)
    if (picked == ThemeChoice.WALLPAPER && android.os.Build.VERSION.SDK_INT < 31) {
        Text("This phone's Android is older than 12, so it uses Siren's purple instead.", style = MaterialTheme.typography.bodySmall, color = Warn)
    }
    var driving by remember { mutableStateOf(Prefs(context).drivingView) }
    androidx.compose.material3.HorizontalDivider()
    Row(Modifier.fillMaxWidth().clickable { driving = !driving; Prefs(context).drivingView = driving }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Driving view when sideways")
            Text("While scanning with the phone sideways (a dash mount, say): one big status card, the next thing nearby, and big Mute and Map buttons.",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        androidx.compose.material3.Switch(checked = driving, onCheckedChange = { driving = it; Prefs(context).drivingView = it })
    }
    if (picked == ThemeChoice.AUTO) {
        Text(
            "Switches at sunrise and sunset where you are (from the phone's last known location), or 7 AM and 7 PM without one.",
            style = MaterialTheme.typography.bodySmall, color = Muted,
        )
    }
}

/** Background, card and list colours for a theme's preview tile. */
private fun preview(t: ThemeChoice): List<Color> = when (t) {
    ThemeChoice.NAVY -> listOf(Color(0xFF0E1420), Color(0xFF12301F), Color(0xFF172033))
    ThemeChoice.WALLPAPER -> listOf(Color(0xFF141218), Color(0xFF12301F), Color(0xFF4A4458))
    ThemeChoice.MIDNIGHT -> listOf(Color(0xFF000000), Color(0xFF061A0D), Color(0xFF0E0E10))
    ThemeChoice.DAYLIGHT -> listOf(Color(0xFFF4F6FA), Color(0xFFE7F6EC), Color(0xFFFFFFFF))
    ThemeChoice.CONTRAST -> listOf(Color(0xFF000000), Color(0xFF00E676), Color(0xFFFFD400))
    ThemeChoice.AUTO -> listOf(Color(0xFFF4F6FA), Color(0xFF000000), Color(0xFF000000))
}

@Composable
private fun ThemeTile(t: ThemeChoice, selected: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val c = preview(t)
    Column(
        modifier
            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
            .background(MaterialTheme.colorScheme.surfaceContainer, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onPick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val inner = RoundedCornerShape(10.dp)
        if (t == ThemeChoice.AUTO) {
            Row(Modifier.fillMaxWidth().height(64.dp).background(c[0], inner)) {
                Box(Modifier.weight(1f).fillMaxHeight().background(c[0], RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp)))
                Box(Modifier.weight(1f).fillMaxHeight().background(c[1], RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp)))
            }
        } else {
            Column(
                Modifier.fillMaxWidth().height(64.dp).background(c[0], inner).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.fillMaxWidth().height(18.dp).background(c[1], RoundedCornerShape(5.dp)))
                Box(Modifier.fillMaxWidth().height(10.dp).background(c[2], RoundedCornerShape(4.dp)))
                Box(Modifier.fillMaxWidth(0.7f).height(10.dp).background(c[2], RoundedCornerShape(4.dp)))
            }
        }
        Text(t.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
