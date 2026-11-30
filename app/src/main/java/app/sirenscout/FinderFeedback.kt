package app.sirenscout

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.os.Build

/** The finder's taps and "warmer" chirp; [Prefs.finderFeedback] picks beeps, vibration or both. */
object FinderFeedback {
    const val BEEPS = 0
    const val VIBRATE = 1
    const val BOTH = 2

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)

    /** A tap that gets longer and stronger as the signal rises ([level] 0..1). */
    fun tap(context: Context, level: Float) {
        val ms = (20 + level * 60).toLong()
        val amp = (60 + level * 195).toInt().coerceIn(1, 255)
        runCatching { vibrator(context)?.vibrate(VibrationEffect.createOneShot(ms, amp)) }
    }

    /** The strongest reading yet on this hunt: a rising chirp and/or a double tap. */
    fun warmer(context: Context, mode: Int) {
        if (mode != VIBRATE) runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 90)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 400)
        }
        if (mode != BEEPS) runCatching { vibrator(context)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 60, 80, 60), -1)) }
    }
}
