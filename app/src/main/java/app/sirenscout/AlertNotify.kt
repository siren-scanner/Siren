package app.sirenscout

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Every alert goes through [alert]: each kind of alert has its own Sound and Notify switch, and
 * with both off it makes no sound and no notification (it still shows in Siren's lists).
 */
object AlertNotify {
    enum class Kind(val label: String, val tone: AlertSound.Kind) {
        POLICE("Police equipment nearby", AlertSound.Kind.POLICE),
        FOLLOWING("Police equipment traveling with you", AlertSound.Kind.POLICE),
        TRACKER("Unknown tracker traveling with you", AlertSound.Kind.TRACKER),
        RADIO("Public-safety radio transmitting", AlertSound.Kind.RADIO),
        SURVEILLANCE("Flock, plate readers and other surveillance (heard nearby or mapped ahead)", AlertSound.Kind.CAMERA),
        FAKE_WIFI("Possible fake Wi-Fi (evil twin)", AlertSound.Kind.OTHER),
        GLASSES("Camera glasses nearby", AlertSound.Kind.OTHER),
        SKIMMER("Possible card skimmer (gas pump, ATM)", AlertSound.Kind.OTHER),
        POLICE_CAR("Possible police vehicle", AlertSound.Kind.POLICE),
        PLACE_WATCH("New devices where you're watching", AlertSound.Kind.OTHER),
        SPEED_CAMERA("Speed or red-light camera ahead", AlertSound.Kind.SPEED_CAMERA),
        HOTSPOT("Traffic-stop hotspot ahead", AlertSound.Kind.SPEED_CAMERA),
        CRASH_HOTSPOT("Crash hotspot ahead", AlertSound.Kind.SPEED_CAMERA),
        CRIME("Car break-ins, car thefts or robberies reported often near here", AlertSound.Kind.OTHER),
        AIR("Drones and police aircraft", AlertSound.Kind.AIR),
        FLIGHTS("Tracked flight updates", AlertSound.Kind.AIR),
        OTHER("Fleet gear and fire / EMS", AlertSound.Kind.OTHER),
    }

    fun forCategory(category: Category) = when (category) {
        Category.POLICE -> Kind.POLICE
        Category.RADIO -> Kind.RADIO
        Category.TRACKER -> Kind.TRACKER
        Category.SURVEILLANCE -> Kind.SURVEILLANCE
        Category.GLASSES -> Kind.GLASSES
        Category.SKIMMER -> Kind.SKIMMER
        Category.FIRE_EMS, Category.FLEET -> Kind.OTHER
    }

    /** A mapped camera ahead: plate readers (Flock and others) share the surveillance switches. */
    fun forCamera(kind: CameraKind) = if (kind == CameraKind.PLATE_READER) Kind.SURVEILLANCE else Kind.SPEED_CAMERA

    private fun sp(context: Context) = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)
    private fun notifyKey(kind: Kind) = "notify_${kind.name.lowercase()}"
    private fun soundKey(kind: Kind) = "alert_sound_${kind.name.lowercase()}"

    /** Camera glasses and card skimmers shared one "privacy" alert before 1.1.28; each starts from its old switches. */
    private fun legacyKey(key: String) = key.replace("_glasses", "_privacy").replace("_skimmer", "_privacy").takeIf { it != key }
    private fun read(context: Context, key: String): Boolean {
        val sp = sp(context)
        return sp.getBoolean(key, legacyKey(key)?.let { sp.getBoolean(it, true) } ?: true)
    }

    fun enabled(context: Context, kind: Kind): Boolean { migrate(context); return read(context, notifyKey(kind)) }
    fun setEnabled(context: Context, kind: Kind, on: Boolean) { migrate(context); sp(context).edit().putBoolean(notifyKey(kind), on).apply() }
    fun soundOn(context: Context, kind: Kind): Boolean { migrate(context); return read(context, soundKey(kind)) }
    fun setSound(context: Context, kind: Kind, on: Boolean) { migrate(context); sp(context).edit().putBoolean(soundKey(kind), on).apply() }

    /**
     * Plays [kind]'s sound and posts [builder] as notification [id], each only if switched on.
     * [deviceKey] identifies what it's about, for "Mute this". While snoozed (Snooze) there's no
     * sound or voice and the notification shows quietly; a muted device doesn't alert at all.
     */
    fun alert(context: Context, kind: Kind, id: Int, builder: NotificationCompat.Builder, deviceKey: String? = null) {
        if (Snooze.deviceMuted(deviceKey)) return
        val snoozed = Snooze.active(context)
        val sound = soundOn(context, kind) && !snoozed
        if (sound) AlertSound.play(context, kind.tone)
        if (snoozed) builder.setSilent(true)
        builder.addAction(0, "Snooze all ${Snooze.minutesSetting(context)} min", AlertActionReceiver.snoozeIntent(context, id))
        if (deviceKey != null) builder.addAction(0, "Mute this 30 min", AlertActionReceiver.muteIntent(context, deviceKey, id))
        val n = builder.build()
        if (sound && Prefs(context).speakAlerts) {
            n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.let { Speaker.say(context, Speaker.spoken(it.toString())) }
        }
        val title = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString()
        // Siren is open on screen: it shows the alert itself (sound still plays), so no notification on top.
        if (WifiNudge.sirenOnScreen) {
            if (enabled(context, kind) && title != null) {
                InAppAlerts.show(title, n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString(), n.contentIntent)
            }
            return
        }
        if (enabled(context, kind)) runCatching { NotificationManagerCompat.from(context).notify(id, n) }
        // The floating bubble's card (if it's showing): what, how far, how sure.
        if (title != null && Bubble.enabled(context)) {
            val sure = deviceKey?.let { Detections.items.value[it] }?.signature?.confidence?.name?.lowercase()?.let { "$it confidence" }
            val detail = listOfNotNull(n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString(), sure).joinToString(" · ")
            Bubble.alertCard(context, title, detail)
        }
    }

    /**
     * Before 1.1.10 sounds were switched per tone (shared by several alerts) and mapped plate
     * readers had their own notification switch. Each alert now has both; values come from the old
     * switches, and the surveillance ones stay off if any old switch that covered Flock was off.
     */
    internal fun migratedValues(old: (String, Boolean) -> Boolean, oldSound: (AlertSound.Kind) -> Boolean): Map<String, Boolean> {
        val out = HashMap<String, Boolean>()
        out[notifyKey(Kind.SURVEILLANCE)] = old("notify_surveillance", true) && old("notify_plate_reader", true)
        for (k in Kind.entries) out[soundKey(k)] = oldSound(k.tone)
        out[soundKey(Kind.SURVEILLANCE)] = oldSound(AlertSound.Kind.CAMERA) && oldSound(AlertSound.Kind.OTHER)
        return out
    }

    private const val MIGRATED = "alerts_v2"
    @Volatile private var migrated = false

    @Synchronized
    private fun migrate(context: Context) {
        if (migrated) return
        val sp = sp(context)
        if (!sp.getBoolean(MIGRATED, false)) {
            val prefs = Prefs(context)
            val values = migratedValues({ k, d -> sp.getBoolean(k, d) }) { AlertSound.enabled(prefs, it) }
            sp.edit().apply { values.forEach { (k, v) -> putBoolean(k, v) } }.putBoolean(MIGRATED, true).apply()
        }
        migrated = true
    }
}
