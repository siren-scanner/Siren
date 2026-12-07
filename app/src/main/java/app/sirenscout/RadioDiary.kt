package app.sirenscout

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A small file of what the radio dongle did over the last few days: plugged in / unplugged, driver
 * started / stopped, connected / lost, and a one-line summary every few minutes. No places, no
 * device IDs. Survives restarts, so one problem report covers a whole day of drives.
 */
object RadioDiary {
    private const val KEEP_MS = 3L * 24 * 3600_000
    private const val MAX_BYTES = 200_000L
    const val SUMMARY_MS = 5L * 60_000
    @Volatile private var file: File? = null
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    fun init(context: Context) {
        if (file != null) return
        file = File(context.filesDir, "radio-diary.txt").also { prune(it, System.currentTimeMillis()) }
    }

    @Synchronized fun add(text: String, now: Long = System.currentTimeMillis()) {
        val f = file ?: return
        runCatching {
            f.appendText("$now ${stamp.format(Date(now))} $text\n")
            if (f.length() > MAX_BYTES) prune(f, now)
        }
    }

    /** Lines kept, oldest first, without the sort key. */
    @Synchronized fun lines(): List<String> = runCatching { file?.readLines().orEmpty().map { it.substringAfter(' ') } }.getOrDefault(emptyList())

    @Synchronized fun clear() { runCatching { file?.writeText("") } }

    private fun prune(f: File, now: Long) = runCatching {
        if (!f.exists()) return@runCatching
        val kept = keep(f.readLines(), now)
        f.writeText(if (kept.isEmpty()) "" else kept.joinToString("\n", postfix = "\n"))
    }

    /** Drops lines older than 3 days, then the oldest until under the size cap. Pure, for testing. */
    internal fun keep(lines: List<String>, now: Long): List<String> {
        val recent = lines.filter { (it.substringBefore(' ').toLongOrNull() ?: 0L) >= now - KEEP_MS }
        var size = recent.sumOf { it.length + 1L }
        var from = 0
        while (size > MAX_BYTES * 3 / 4 && from < recent.size) { size -= recent[from].length + 1; from++ }
        return recent.subList(from, recent.size)
    }

    /** The diary for a problem report: summaries collapsed when nothing happened, newest last. */
    fun forReport(maxChars: Int): String {
        val out = ArrayDeque<String>()
        var chars = 0
        for (l in lines().asReversed()) {
            if (chars + l.length + 1 > maxChars) break
            out.addFirst(l); chars += l.length + 1
        }
        return out.joinToString("\n")
    }
}
