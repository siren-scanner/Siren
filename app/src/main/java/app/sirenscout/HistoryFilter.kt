package app.sirenscout

import java.time.LocalDate
import java.time.ZoneId

/** What a History row counts as, for the type chips: a signature's category, or no match at all. */
enum class HistoryKind(val label: String, val category: Category?) {
    POLICE("Police", Category.POLICE),
    FIRE_EMS("Fire / EMS", Category.FIRE_EMS),
    FLEET("Fleet gear", Category.FLEET),
    SURVEILLANCE("Plate readers / surveillance", Category.SURVEILLANCE),
    TRACKER("Trackers", Category.TRACKER),
    GLASSES("Camera glasses", Category.GLASSES),
    SKIMMER("Card skimmers", Category.SKIMMER),
    RADIO("Radio", Category.RADIO),
    UNMATCHED("No match", null),
    ;

    companion object {
        fun of(d: Detection): HistoryKind = entries.firstOrNull { it.category != null && it.category == d.signature?.category } ?: UNMATCHED
    }
}

/** Quick time ranges for History; CUSTOM uses the picked from / to. */
enum class HistoryRange(val label: String) { ANY("Any time"), HOUR("Last hour"), TODAY("Today"), YESTERDAY("Yesterday"), WEEK("Last 7 days"), CUSTOM("Custom") }

/**
 * The History tab's search: words to find, a time window, and the kinds of alert to show.
 * An encounter is in the window when any part of it overlaps it.
 */
data class HistoryFilter(
    val query: String = "",
    val range: HistoryRange = HistoryRange.ANY,
    /** For [HistoryRange.CUSTOM]: epoch millis, either end may be open. */
    val customFrom: Long? = null,
    val customTo: Long? = null,
    /** Empty = every kind. */
    val kinds: Set<HistoryKind> = emptySet(),
) {
    val isActive get() = query.isNotBlank() || range != HistoryRange.ANY || kinds.isNotEmpty()

    /** The window as (from, to) epoch millis; null ends are open. */
    fun window(now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<Long?, Long?> {
        val today = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
        fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        return when (range) {
            HistoryRange.ANY -> null to null
            HistoryRange.HOUR -> now - 3_600_000L to null
            HistoryRange.TODAY -> start(today) to null
            HistoryRange.YESTERDAY -> start(today.minusDays(1)) to start(today) - 1
            HistoryRange.WEEK -> start(today.minusDays(6)) to null
            HistoryRange.CUSTOM -> customFrom to customTo
        }
    }

    /** [aiText]: the on-device AI's label and reasoning for the row, if any, so they're searchable too. */
    fun matches(d: Detection, now: Long, aiText: String? = null, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        if (kinds.isNotEmpty() && HistoryKind.of(d) !in kinds) return false
        val (from, to) = window(now, zone)
        if (from != null && d.lastSeen < from) return false
        if (to != null && d.firstSeen > to) return false
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val text = searchText(d, aiText)
        return words.all { it in text }
    }

    companion object {
        /** Everything a search looks through: names, address, maker, signature, why it matched, AI's guess. */
        fun searchText(d: Detection, aiText: String? = null): String = listOfNotNull(
            d.name, d.id, d.guess, d.signature?.label, d.signature?.category?.label, d.reason, d.adSummary, d.source.label, aiText,
        ).joinToString(" \u0000 ").lowercase()
    }
}
