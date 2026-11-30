package app.sirenscout

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Spoken alerts (Settings > Alerts > Speak alerts): says an alert's title through the phone's
 * text-to-speech, like navigation directions, so it can be heard without looking.
 */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = ArrayList<String>()

    @Synchronized
    fun say(context: Context, text: String) {
        if (ready) { speak(text); return }
        pending += text
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            synchronized(this) {
                if (status != TextToSpeech.SUCCESS) {
                    AppLog.w("Spoken alerts: no text-to-speech engine on this phone")
                    tts = null
                    pending.clear()
                    return@synchronized
                }
                tts?.language = Locale.getDefault()
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                ready = true
                pending.forEach(::speak)
                pending.clear()
            }
        }
    }

    private fun speak(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "siren-${text.hashCode()}")
    }

    /** "Police equipment nearby: Axon body camera / Signal / Fleet" reads better without the slashes. */
    fun spoken(title: String) = title.replace(" / ", ", ").replace("·", ",")
}
