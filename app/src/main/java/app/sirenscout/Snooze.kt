package app.sirenscout

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Snooze, like a radar detector's mute (after RF Sentinel's speaker button and notification
 * actions): every alert stays silent - no sound, no voice - for a while, its notification shows
 * quietly, and the lists keep updating. Separately, "Mute this" silences one device for 30 minutes.
 */
object Snooze {
    val CHOICES = listOf(5, 10, 15, 30, 60)
    const val FOREVER = Long.MAX_VALUE
    const val MUTE_ONE_MS = 30 * 60_000L

    /** When the snooze ends (ms); 0 = not snoozed, [FOREVER] = until turned back on. */
    val until = MutableStateFlow(0L)
    private val mutedDevices = HashMap<String, Long>()
    private var loaded = false

    private fun sp(context: Context) = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        until.value = sp(context).getLong("snooze_until", 0L)
    }

    fun minutesSetting(context: Context) = sp(context).getInt("snooze_minutes", 30).takeIf { it in CHOICES } ?: 30
    fun setMinutesSetting(context: Context, m: Int) = sp(context).edit().putInt("snooze_minutes", m).apply()

    fun snoozeFor(context: Context, minutes: Int, now: Long = System.currentTimeMillis()) = set(context, now + minutes * 60_000L)
    fun forever(context: Context) = set(context, FOREVER)
    fun resume(context: Context) = set(context, 0L)

    private fun set(context: Context, value: Long) {
        load(context)
        until.value = value
        sp(context).edit().putLong("snooze_until", value).apply()
    }

    fun active(context: Context, now: Long = System.currentTimeMillis()): Boolean { load(context); return isActive(until.value, now) }

    fun isActive(until: Long, now: Long) = until > now

    /** Whole minutes left, rounded up; null when not snoozed, -1 when it's until turned back on. */
    fun minutesLeft(until: Long, now: Long): Long? = when {
        until == FOREVER -> -1
        until <= now -> null
        else -> (until - now + 59_999) / 60_000
    }

    @Synchronized
    fun muteDevice(key: String, now: Long = System.currentTimeMillis()) { mutedDevices[key] = now + MUTE_ONE_MS }

    @Synchronized
    fun deviceMuted(key: String?, now: Long = System.currentTimeMillis()): Boolean {
        if (key == null) return false
        val t = mutedDevices[key] ?: return false
        if (t <= now) { mutedDevices.remove(key); return false }
        return true
    }
}

/** The "Snooze all" and "Mute this" buttons on alert notifications. */
class AlertActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SNOOZE -> Snooze.snoozeFor(context, Snooze.minutesSetting(context))
            ACTION_MUTE -> intent.getStringExtra(EXTRA_KEY)?.let { Snooze.muteDevice(it) }
        }
        val id = intent.getIntExtra(EXTRA_NOTIFICATION, 0)
        if (id != 0) runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    companion object {
        private const val ACTION_SNOOZE = "app.sirenscout.action.SNOOZE_ALERTS"
        private const val ACTION_MUTE = "app.sirenscout.action.MUTE_DEVICE"
        private const val EXTRA_KEY = "key"
        private const val EXTRA_NOTIFICATION = "notification"

        fun snoozeIntent(context: Context, notificationId: Int): PendingIntent = PendingIntent.getBroadcast(
            context, notificationId,
            Intent(context, AlertActionReceiver::class.java).setAction(ACTION_SNOOZE).putExtra(EXTRA_NOTIFICATION, notificationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun muteIntent(context: Context, key: String, notificationId: Int): PendingIntent = PendingIntent.getBroadcast(
            context, key.hashCode(),
            Intent(context, AlertActionReceiver::class.java).setAction(ACTION_MUTE)
                .putExtra(EXTRA_KEY, key).putExtra(EXTRA_NOTIFICATION, notificationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/**
 * The speaker on the main screen: tap to snooze for the length set in Settings > Alerts (or, while
 * snoozed, to bring the sound back); hold for other lengths. Shows the minutes left.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SnoozeButton() {
    val context = LocalContext.current
    remember { Snooze.load(context) }
    val until by Snooze.until.collectAsStateWithLifecycle()
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(15_000) } }
    val left = Snooze.minutesLeft(until, maxOf(now, System.currentTimeMillis()))
    var menu by remember { mutableStateOf(false) }
    val label = when {
        left == null -> "🔊"
        left < 0 -> "🔇 off"
        else -> "🔇 $left"
    }
    Box {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (left != null) Color(0xFFFFB300) else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .semantics {
                    contentDescription = when {
                        left == null -> "Snooze alerts ${Snooze.minutesSetting(context)} min (hold for more)"
                        left < 0 -> "Alerts silenced until turned back on - tap for sound"
                        else -> "Alerts snoozed, $left min left - tap for sound"
                    }
                }
                .combinedClickable(
                    onClick = { if (left != null) Snooze.resume(context) else Snooze.snoozeFor(context, Snooze.minutesSetting(context)) },
                    onLongClick = { menu = true },
                ),
        ) {
            Text(
                label,
                color = if (left != null) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (left != null) DropdownMenuItem(text = { Text("Sound back on") }, onClick = { menu = false; Snooze.resume(context) })
            Snooze.CHOICES.forEach { m ->
                DropdownMenuItem(text = { Text("Snooze $m min") }, onClick = { menu = false; Snooze.snoozeFor(context, m) })
            }
            DropdownMenuItem(text = { Text("Until I turn it back on") }, onClick = { menu = false; Snooze.forever(context) })
        }
    }
}
