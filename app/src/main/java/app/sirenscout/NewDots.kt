package app.sirenscout

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Blue dots for new features, like a car's settings after an update: a settings section that got
 * something new since you last opened it shows a dot (and so does the main screen's Settings
 * button) until you open it. A fresh install shows none.
 *
 * When a release adds or changes something in a section, set that section's entry in [NEW_SINCE]
 * to the release's versionCode.
 */
object NewDots {
    /** Settings section (SettingsPage name) -> versionCode of the release that last added something to it. */
    val NEW_SINCE = mapOf(
        "APPEARANCE" to 135, // 1.1.33 themes, driving view
        "ALERTS" to 130,   // 1.1.10 Sound/Notify per alert, 1.1.13 speak alerts, 1.1.14 snooze length, 1.1.19 floating bubble, 1.1.28 glasses / skimmers split
        "AIR" to 141,      // 1.1.18 drones over Wi-Fi Aware, 2.0.5 aircraft from the radio dongle
        "RADIO" to 139,    // 2.0.2 receiver setup guide, 2.0.3 radio check-up
        "HELP" to 139,     // 2.0.3 send problem report, Ask Siren
        "CAR" to 118,      // 1.1.16 start in the car
        "STORAGE" to 123,  // 1.1.21 cameras ahead of time
        "SCANNING" to 142, // 1.1.24 screen on while charging, 1.1.30 start-in-the-car moved here, 1.1.32 car picker drop-down, 2.0.6 location all the time
        "POLICE" to 141,   // 1.1.27 crime hotspots, 1.1.31 US fatal crashes, 2.0.5 busy times of day
        "AI" to 131,       // 1.1.29 AI helpers, second opinion, scan summaries
    )
    /** Installs that had Siren before dots existed are treated as coming from 1.1.9. */
    private const val OLD_INSTALL_BASELINE = 111

    val unseen = MutableStateFlow<Set<String>>(emptySet())
    private var loaded = false

    private fun sp(context: Context) = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val sp = sp(context)
        if (!sp.contains("dots_baseline")) {
            val fresh = Onboarding.needsSetup(context)
            sp.edit().putInt("dots_baseline", if (fresh) BuildConfig.VERSION_CODE else OLD_INSTALL_BASELINE).apply()
        }
        unseen.value = compute(NEW_SINCE, sp.getInt("dots_baseline", BuildConfig.VERSION_CODE)) { sp.getInt("dots_seen_$it", 0) }
    }

    /** Sections whose newest change is newer than both the baseline and when they were last opened. */
    fun compute(newSince: Map<String, Int>, baseline: Int, seen: (String) -> Int): Set<String> =
        newSince.filter { (page, since) -> since > maxOf(baseline, seen(page)) }.keys

    fun opened(context: Context, page: String) {
        if (page !in unseen.value) return
        sp(context).edit().putInt("dots_seen_$page", BuildConfig.VERSION_CODE).apply()
        unseen.value = unseen.value - page
    }
}

/** The blue dot itself. */
@Composable
fun NewDot(modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).clip(CircleShape).background(Color(0xFF2196F3)).semantics { contentDescription = "New" })
}
