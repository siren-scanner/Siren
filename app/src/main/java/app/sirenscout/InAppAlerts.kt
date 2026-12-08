package app.sirenscout

import android.app.PendingIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Alerts raised while Siren is open on screen: shown as a banner at the top of the app instead of
 * an Android notification on top of the app's own display.
 */
object InAppAlerts {
    data class Alert(val title: String, val text: String?, val open: PendingIntent?, val at: Long = System.currentTimeMillis())

    val current = MutableStateFlow<Alert?>(null)

    fun show(title: String, text: String?, open: PendingIntent?) { current.value = Alert(title, text, open) }

    fun dismiss() { current.value = null }

    const val SHOW_MS = 10_000L
}

@Composable
fun InAppAlertBanner() {
    val alert by InAppAlerts.current.collectAsStateWithLifecycle()
    // Each alert stays up for a while, then goes by itself.
    LaunchedEffect(alert) { alert?.let { delay(InAppAlerts.SHOW_MS); if (InAppAlerts.current.value === it) InAppAlerts.dismiss() } }
    // The last alert stays drawn while the banner slides away.
    var shown by remember { mutableStateOf<InAppAlerts.Alert?>(null) }
    if (alert != null) shown = alert
    AnimatedVisibility(visible = alert != null, enter = slideInVertically { -it }, exit = slideOutVertically { -it }) {
        val a = shown ?: return@AnimatedVisibility
        Surface(
            Modifier.safeDrawingPadding().padding(12.dp).fillMaxWidth()
                .clickable { runCatching { a.open?.send() }; InAppAlerts.dismiss() },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shadowElevation = 8.dp,
        ) {
            Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.title, fontWeight = FontWeight.Bold)
                    a.text?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                TextButton(onClick = { InAppAlerts.dismiss() }) { Text("OK", color = MaterialTheme.colorScheme.inversePrimary) }
            }
        }
    }
}
