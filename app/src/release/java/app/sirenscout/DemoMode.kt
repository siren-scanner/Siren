package app.sirenscout

import android.app.Activity
import android.content.Intent

/** Demo data for screenshots exists only in debug builds; release builds do nothing. */
object DemoMode {
    const val active = false
    /** Unused in release builds; here so shared code compiles (see the debug DemoMode). */
    const val LAT = 0.0
    const val LON = 0.0

    fun maybeStart(activity: Activity, intent: Intent?) = Unit
}
