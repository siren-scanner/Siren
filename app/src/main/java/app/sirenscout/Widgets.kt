package app.sirenscout

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

/**
 * Starting and stopping from outside the app (Quick Settings tile, home-screen widget). Starts
 * the scan directly when everything is ready, else opens Siren to ask (permissions, Bluetooth).
 */
object ScanControl {
    const val EXTRA_START = "app.sirenscout.START"

    fun running() = Detections.status.value.running

    fun ready(context: Context): Boolean {
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 31) { add(Manifest.permission.BLUETOOTH_SCAN); add(Manifest.permission.BLUETOOTH_CONNECT) }
        }
        if (perms.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }) return false
        return context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    }

    /** True when the scan was started here; false when Siren has to be opened to do it. */
    fun start(context: Context): Boolean {
        if (!ready(context)) return false
        return runCatching { ContextCompat.startForegroundService(context, Intent(context, ScanService::class.java)) }.isSuccess
    }

    fun stop(context: Context) {
        runCatching { context.startService(Intent(context, ScanService::class.java).setAction(ScanService.ACTION_STOP)) }
    }

    fun openAndStart(context: Context) = Intent(context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(EXTRA_START, true)

    /** Tell the tile and widgets the state changed. */
    fun changed(context: Context) {
        runCatching { TileService.requestListeningState(context, ComponentName(context, ScanTileService::class.java)) }
        StatusWidget.updateAll(context)
    }
}

/** What the widget shows: same rules as the main screen's red banner. */
data class Threat(val running: Boolean, val nearby: Int, val flagged: Int, val alerting: Int, val top: String?) {
    companion object {
        fun now(context: Context, now: Long = System.currentTimeMillis()): Threat {
            val running = ScanControl.running()
            if (!running) return Threat(false, 0, 0, 0, null)
            val hidden = Hidden.rules.value
            val visible = Detections.items.value.values.filterNot(hidden::hides).filter { now - it.lastSeen < 60_000 }
            val matches = visible.filter { Crowds.isMatch(it, visible, now) }
            val active = matches.filter {
                it.signature?.category != Category.TRACKER && now - it.lastSeen < Detections.ACTIVE_WINDOW_MS &&
                    VehicleRouters.mayAlert(context, it, matches, now)
            }
            val top = active.maxByOrNull { it.rssi }?.signature?.category?.label
            return Threat(true, visible.size, matches.size, active.size, top)
        }
    }

    val headline get() = when {
        !running -> "Siren · not scanning"
        alerting > 0 -> "⚠ ${top ?: "Alert"}" + if (alerting > 1) " (+${alerting - 1})" else ""
        else -> "✓ All clear"
    }
    val counts get() = if (running) "$nearby nearby · $flagged flagged" else "Tap ▶ to start"
}

/** Quick Settings tile: one tap starts or stops scanning (after RF Sentinel's ScanTileService). */
class ScanTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        update(ScanControl.running())
    }

    override fun onClick() {
        super.onClick()
        if (ScanControl.running()) {
            ScanControl.stop(this)
            update(false)
        } else if (ScanControl.start(this)) {
            update(true)
        } else openApp()
    }

    private fun update(running: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (running) "Scanning" else "Off"
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openApp() {
        val intent = ScanControl.openAndStart(this)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        else startActivityAndCollapse(intent)
    }
}

/** Home-screen widget: threat level, counts and start / stop (after RF Sentinel's StatusWidget). */
class StatusWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context, manager, ids)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_TOGGLE) return
        if (ScanControl.running()) ScanControl.stop(context)
        else if (!ScanControl.start(context)) context.startActivity(ScanControl.openAndStart(context))
        updateAll(context)
    }

    companion object {
        private const val ACTION_TOGGLE = "app.sirenscout.widget.TOGGLE"
        private var lastShown: Threat? = null

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, StatusWidget::class.java)) }.getOrNull() ?: return
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val t = Threat.now(context)
            lastShown = t
            val v = RemoteViews(context.packageName, R.layout.widget_status)
            v.setTextViewText(R.id.widgetThreat, t.headline)
            v.setInt(
                R.id.widgetThreat, "setBackgroundResource",
                when { !t.running -> R.drawable.widget_chip_idle; t.alerting > 0 -> R.drawable.widget_chip_alert; else -> R.drawable.widget_chip_clear },
            )
            v.setTextViewText(R.id.widgetCounts, t.counts)
            v.setTextViewText(R.id.widgetToggle, if (t.running) "■" else "▶")
            v.setContentDescription(R.id.widgetToggle, if (t.running) "Stop scanning" else "Start scanning")
            v.setOnClickPendingIntent(
                R.id.widgetToggle,
                PendingIntent.getBroadcast(context, 0, Intent(context, StatusWidget::class.java).setAction(ACTION_TOGGLE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            v.setOnClickPendingIntent(
                R.id.widgetBody,
                PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            manager.updateAppWidget(ids, v)
        }

        /** Only redraw when something on it changed (called every few seconds while scanning). */
        fun maybeUpdate(context: Context) { if (Threat.now(context) != lastShown) updateAll(context) }
    }
}
