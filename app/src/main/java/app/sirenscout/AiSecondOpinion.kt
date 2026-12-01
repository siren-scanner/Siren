package app.sirenscout

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A second opinion from the on-device AI on weak matches: low-confidence police or fleet gear
 * (routers, printers, talk buttons) that is just as often in a shop or a home. When the name reads
 * like a business or home ("The Storage Center_5g", "ecoATM"), the match stays listed but doesn't
 * alert. It can only ever quiet an alert, never cause one, and other police or fire / EMS gear heard
 * at the same time overrides it. Answers are remembered per name, so each is asked about once.
 */
object AiSecondOpinion {
    private const val BATCH = 6

    data class Opinion(val verdict: AiPrompts.Verdict, val why: String)

    val opinions = MutableStateFlow<Map<String, Opinion>>(emptyMap())
    @Volatile private var prefs: SharedPreferences? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences("ai_opinions", Context.MODE_PRIVATE)
        prefs = sp
        opinions.value = sp.all.mapNotNull { (k, v) ->
            val (verdict, why) = (v as? String)?.split('|', limit = 2)?.takeIf { it.size == 2 } ?: return@mapNotNull null
            runCatching { k to Opinion(AiPrompts.Verdict.valueOf(verdict), why) }.getOrNull()
        }.toMap()
    }

    fun clear(context: Context) {
        init(context)
        prefs?.edit()?.clear()?.apply()
        opinions.value = emptyMap()
    }

    /** Weak enough to ask about: low confidence, police or fleet, with a name to judge by. */
    fun weak(sig: Signature?, name: String?) =
        sig != null && name != null && sig.confidence == Confidence.LOW && (sig.category == Category.FLEET || sig.category == Category.POLICE)

    fun key(sig: Signature, name: String) = "${sig.id}|" + name.lowercase().replace(Regex("[0-9]+"), "#").trim()

    fun opinion(sig: Signature?, name: String?): Opinion? =
        if (!weak(sig, name)) null else opinions.value[key(sig!!, name!!)]

    /** Whether the AI's opinion keeps this match from alerting. */
    fun quiets(context: Context, sig: Signature?, name: String?, all: Collection<Detection>, now: Long): Boolean {
        if (!AiAsk.available(context) || !Prefs(context).aiQuietWeak) return false
        init(context) // the scanner may run without the app ever opening
        val o = opinion(sig, name) ?: return false
        if (o.verdict != AiPrompts.Verdict.BUSINESS && o.verdict != AiPrompts.Verdict.HOME) return false
        return !VehicleRouters.corroborated(all, now)
    }

    fun candidates(items: Collection<Detection>): List<Detection> = items.asSequence()
        .filter { weak(it.signature, it.name) && key(it.signature!!, it.name!!) !in opinions.value }
        .distinctBy { key(it.signature!!, it.name!!) }
        .sortedByDescending { it.lastSeen }
        .take(BATCH)
        .toList()

    /** Asks about any new weak matches; returns how many were answered. */
    suspend fun step(context: Context): Int {
        init(context)
        if (!Prefs(context).aiQuietWeak) return 0
        val batch = candidates(Detections.items.value.values)
        if (batch.isEmpty()) return 0
        val parsed = AiPrompts.parseSecondOpinion(AiAsk.generate(context, AiPrompts.secondOpinion(batch)), batch.size)
        val new = batch.mapIndexedNotNull { i, d -> parsed[i + 1]?.let { (v, why) -> key(d.signature!!, d.name!!) to Opinion(v, why) } }.toMap()
        if (new.isNotEmpty()) {
            opinions.value = opinions.value + new
            prefs?.edit()?.apply { new.forEach { (k, o) -> putString(k, "${o.verdict.name}|${o.why}") } }?.apply()
        }
        return new.size
    }
}
