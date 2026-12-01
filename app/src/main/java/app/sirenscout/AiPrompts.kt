package app.sirenscout

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Prompts for the on-device AI's helpers, and readers for its answers. Kept free of Android so
 * they can be tested. The model is small and often wrong, so every answer is checked here before
 * use, and the facts it works from are worked out by Siren, not left to the model.
 */
object AiPrompts {
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

    private fun local(ms: Long, zone: ZoneId) = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone)

    /** "a Wi-Fi network" etc., for prompts. */
    private fun radio(s: Source) = when (s) {
        Source.BLE -> "Bluetooth LE device"
        Source.BT_CLASSIC -> "Bluetooth device"
        Source.WIFI -> "Wi-Fi network"
        Source.RF -> "radio transmission"
    }

    // --- 1. Asking History in plain words ---

    /** Names the model may use for alert types, and what they mean in Siren. */
    private val TYPE_WORDS = mapOf(
        "police" to HistoryKind.POLICE, "fire_ems" to HistoryKind.FIRE_EMS, "fleet" to HistoryKind.FLEET,
        "surveillance" to HistoryKind.SURVEILLANCE, "tracker" to HistoryKind.TRACKER, "glasses" to HistoryKind.GLASSES,
        "skimmer" to HistoryKind.SKIMMER, "radio" to HistoryKind.RADIO, "unmatched" to HistoryKind.UNMATCHED,
    )

    fun historyQuery(question: String, now: Long, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        val t = local(now, zone)
        appendLine(
            "Turn a question about a log of radio devices a phone picked up into search filters. " +
                "It is now ${t.format(DateTimeFormatter.ofPattern("EEEE yyyy-MM-dd HH:mm", Locale.US))}. " +
                "\"Afternoon\" is 12:00-17:00, \"morning\" 06:00-12:00, \"evening\" 17:00-21:00, \"night\" 21:00-06:00. " +
                "Types: police, fire_ems, fleet (vehicle routers, light bars), surveillance (Flock, plate readers), " +
                "tracker (AirTag, Tile), glasses (camera glasses), skimmer (card skimmers), radio, unmatched. " +
                "\"Police stuff\" means police. Words are only for names or makers the question mentions " +
                "(\"Axon\", \"Flock\", \"Meta\") - never times, types or places like \"gas station\". " +
                "Answer with exactly these four lines and nothing else:"
        )
        appendLine("words: <words or none>")
        appendLine("from: <yyyy-MM-dd HH:mm or none>")
        appendLine("to: <yyyy-MM-dd HH:mm or none>")
        appendLine("types: <comma-separated types, or all>")
        appendLine()
        append("Question: ").append(question.take(200))
    }

    /** The model's four lines as a filter; null when nothing usable came back. */
    fun parseHistoryQuery(text: String, zone: ZoneId = ZoneId.systemDefault()): HistoryFilter? {
        fun field(name: String) = text.lines().firstNotNullOfOrNull { line ->
            Regex("^\\s*[-*]*\\s*\\**$name\\**\\s*:\\s*\\**\\s*(.*?)\\s*\\**\\s*$", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)?.trim()?.trim('*', '"', '`')
        }
        fun none(v: String?) = v == null || v.isBlank() || v.equals("none", true) || v.equals("all", true) || v.equals("n/a", true)
        fun time(v: String?): Long? = if (none(v)) null else runCatching {
            LocalDateTime.parse(v!!.take(16), stamp).atZone(zone).toInstant().toEpochMilli()
        }.getOrNull()
        val words = field("words").takeUnless(::none).orEmpty()
        var from = time(field("from"))
        var to = time(field("to"))
        if (from != null && to != null && to < from) from = to.also { to = from }
        val kinds = field("types").takeUnless(::none)?.split(',', ';', '/')
            ?.mapNotNull { TYPE_WORDS[it.trim().lowercase().replace(' ', '_').removeSuffix("s")] ?: TYPE_WORDS[it.trim().lowercase()] }
            ?.toSet().orEmpty()
        val f = HistoryFilter(
            query = words.replace(",", " ").trim(),
            range = if (from != null || to != null) HistoryRange.CUSTOM else HistoryRange.ANY,
            customFrom = from, customTo = to, kinds = kinds,
        )
        return f.takeIf { it.isActive }
    }

    // --- 2. Summary of what History shows ---

    /** Counts for a summary, worked out by Siren so the model never has to count. */
    data class Tally(
        /** Distinct devices per category (police, plate readers, ...). */
        val byCategory: Map<Category, Int>,
        /** Police gear Siren is fairly sure about (high or medium confidence). */
        val policeSure: Int,
        /** Flagged devices that traveled with the person, and the longest such stretch. */
        val withYou: Int,
        val longestWithYou: String?,
        /** Trackers heard only in passing (not following): not alerts. */
        val trackersPassing: Int,
        val ordinary: Int,
        val minutes: Long,
    ) {
        val police get() = byCategory[Category.POLICE] ?: 0
        /** Alerts other than police gear (passing trackers don't count). */
        val otherAlerts get() = byCategory.filterKeys { it != Category.POLICE }.values.sum()
    }

    /** One device counts once, however many times it was heard (same match and address). */
    fun tally(items: List<Detection>, from: Long? = null, to: Long? = null): Tally {
        val flagged = items.filter { it.signature != null }.distinctBy { "${it.signature!!.id}|${it.source}|${it.id}" }
        val (trackers, alerts) = flagged.partition { it.signature!!.category == Category.TRACKER }
        val following = trackers.filter { it.withYou != null }
        val counted = alerts + following
        val start = from ?: items.minOfOrNull { it.firstSeen } ?: 0L
        val end = to ?: items.maxOfOrNull { it.lastSeen } ?: start
        return Tally(
            byCategory = counted.groupingBy { it.signature!!.category }.eachCount(),
            policeSure = counted.count { it.signature!!.category == Category.POLICE && it.signature.confidence != Confidence.LOW },
            withYou = counted.count { it.withYou != null },
            longestWithYou = counted.mapNotNull { it.withYou }.maxByOrNull { it.second }?.let(::formatWithYou),
            trackersPassing = trackers.size - following.size,
            ordinary = items.count { it.signature == null },
            minutes = ((end - start) / 60_000).coerceAtLeast(0),
        )
    }

    /** How each category reads in a sentence ("2 plate readers or surveillance sensors"). */
    private fun noun(c: Category) = when (c) {
        Category.POLICE -> "pieces of police equipment"
        Category.FIRE_EMS -> "fire / EMS devices"
        Category.FLEET -> "first-responder vehicle devices (routers, light bars, laptops)"
        Category.RADIO -> "public-safety radio transmissions"
        Category.SURVEILLANCE -> "plate readers or surveillance sensors"
        Category.TRACKER -> "item trackers that traveled with you"
        Category.GLASSES -> "camera glasses"
        Category.SKIMMER -> "possible card skimmers"
    }

    /** [scope]: "this drive" for a scan just stopped, "this stretch of history" for a filtered list. */
    fun historySummary(t: Tally, scope: String): String = buildString {
        appendLine(
            "Write a short recap for someone using a phone app that listens for police and surveillance equipment. Use 2 or 3 " +
                "sentences of plain English in this style: \"During this drive you came across 3 pieces of police equipment and " +
                "4 other alerts: 2 plate readers and 2 first-responder vehicle devices. One of them traveled with you for 12 minutes.\" " +
                "Use exactly the numbers below and say \"$scope\". Do not list individual devices, names, times or places, " +
                "and give no advice. If there were no alerts, say it was quiet."
        )
        appendLine()
        appendLine("Length: about ${t.minutes} minutes")
        appendLine("Police equipment: ${t.police}" + if (t.police > 0) " (${t.policeSure} fairly certain, ${t.police - t.policeSure} only possible)" else "")
        appendLine("Other alerts: ${t.otherAlerts}")
        t.byCategory.filterKeys { it != Category.POLICE }.forEach { (c, n) -> appendLine("  - $n ${noun(c)}") }
        appendLine("Traveled with the person: ${t.withYou}" + (t.longestWithYou?.let { " (longest $it)" } ?: ""))
        if (t.trackersPassing > 0) appendLine("Trackers that only passed by (not alerts): ${t.trackersPassing}")
        appendLine("Ordinary devices heard: ${t.ordinary}")
    }

    // --- 3. What is this? ---

    fun explainDevice(d: Detection, aiGuess: String? = null): String = buildString {
        appendLine(
            "A phone app that listens for police and surveillance equipment picked up the device below. In 2 to 4 short " +
                "sentences of plain English, say what it most likely is and whether it is anything to worry about. Judge by " +
                "the maker and the broadcast details first; names are typed in by owners and are often jokes. If the details " +
                "don't support a real answer, say it can't be told. Never invent a brand or model."
        )
        appendLine()
        appendLine("Kind: ${radio(d.source)}")
        d.name?.let { appendLine("Broadcast name: \"${it.take(40)}\"") }
        d.guess?.let { appendLine("Maker/type from public registries: $it") }
        d.adSummary?.let { appendLine("What it advertises: $it") }
        d.signature?.let { appendLine("The app's own match: ${it.label} (${it.category.label}, ${it.confidence.name.lowercase()} confidence)") }
        d.reason?.let { appendLine("Why the app matched it: $it") }
        aiGuess?.let { appendLine("Earlier quick guess: $it") }
        appendLine("Heard ${d.count} times, strongest ${d.bestRssi} dBm")
        d.withYou?.let { appendLine("It traveled with the person for ${formatWithYou(it)}") }
    }

    // --- 4. Watch-rule helper ---

    data class RuleDraft(val kind: WatchRule.Kind, val value: String, val label: String, val category: Category)

    fun watchRule(d: Detection): String = buildString {
        appendLine(
            "Help write a rule that recognizes devices like the one below the next time a phone hears them. Pick: " +
                "name_contains (a fixed part of the name shared by others of the same kind - drop serial numbers and " +
                "unit numbers at the end), name_exact (only this one name), or prefix (the first three pairs of the " +
                "address, only for Wi-Fi or a fixed address). Category is one of police, fire_ems, fleet, surveillance. " +
                "Answer with exactly these four lines and nothing else:"
        )
        appendLine("kind: <name_contains, name_exact or prefix>")
        appendLine("value: <the text or prefix>")
        appendLine("label: <what it is, under 6 words>")
        appendLine("category: <police, fire_ems, fleet or surveillance>")
        appendLine()
        appendLine("Kind of radio: ${radio(d.source)}")
        appendLine("Address: ${d.id}")
        d.name?.let { appendLine("Name: \"${it.take(40)}\"") }
        d.guess?.let { appendLine("Maker/type: $it") }
        d.signature?.let { appendLine("Current match: ${it.label}") }
    }

    /** The model's draft, checked against the device: a name part must really be in its name, a prefix must fit its address. */
    fun parseWatchRule(text: String, d: Detection): RuleDraft? {
        fun field(name: String) = text.lines().firstNotNullOfOrNull { line ->
            Regex("^\\s*[-*]*\\s*\\**$name\\**\\s*:\\s*\\**\\s*(.*?)\\s*\\**\\s*$", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1)?.trim()?.trim('*', '"', '`', '\'')
        }
        val label = field("label")?.take(60)?.takeIf { it.isNotBlank() } ?: return null
        val category = when (field("category")?.lowercase()?.replace(' ', '_')) {
            "police" -> Category.POLICE
            "fire_ems", "fire", "ems" -> Category.FIRE_EMS
            "fleet" -> Category.FLEET
            "surveillance" -> Category.SURVEILLANCE
            else -> Category.POLICE
        }
        val value = field("value").orEmpty()
        val name = d.name
        return when (field("kind")?.lowercase()?.replace(' ', '_')) {
            "prefix" -> {
                val p = value.uppercase().take(8)
                if (Regex("^([0-9A-F]{2}:){2}[0-9A-F]{2}$").matches(p) && d.id.uppercase().startsWith(p)) RuleDraft(WatchRule.Kind.PREFIX, p, label, category)
                else d.id.takeIf { d.source == Source.WIFI }?.let { RuleDraft(WatchRule.Kind.PREFIX, it.uppercase().take(8), label, category) }
            }
            "name_exact" -> name?.let { RuleDraft(WatchRule.Kind.NAME_EXACT, it, label, category) }
            else -> name?.let { n ->
                // A part that isn't really in the name (or is too short to mean anything) falls back to the whole name.
                val part = value.takeIf { it.length >= 3 && n.contains(it, ignoreCase = true) }
                if (part != null && !part.equals(n, true)) RuleDraft(WatchRule.Kind.NAME_CONTAINS, part, label, category)
                else RuleDraft(WatchRule.Kind.NAME_EXACT, n, label, category)
            }
        }
    }

    // --- 5. Second opinion on weak matches ---

    enum class Verdict { VEHICLE, BUSINESS, HOME, UNSURE }

    fun secondOpinion(items: List<Detection>): String = buildString {
        appendLine(
            "A phone app flagged these devices as possible police, fire or fleet vehicle equipment, but the match is weak: " +
                "the same hardware is sold to shops, offices and homes. For each numbered device, judge from its name whether " +
                "it is in a vehicle (unit or car numbers, agency names, factory default names), a business (shop, office, " +
                "storage, kiosk, ATM, store names), a home, or unsure. Say unsure unless the name makes it clear. " +
                "Answer with exactly one line per device and nothing else:"
        )
        appendLine("number | vehicle, business, home or unsure | why, in under 12 words")
        appendLine()
        items.forEachIndexed { i, d ->
            appendLine("${i + 1}. ${radio(d.source)} | name: \"${d.name.orEmpty().take(40)}\" | matched as: ${d.signature?.label}" +
                (d.guess?.let { " | maker: $it" } ?: ""))
        }
    }

    private val OPINION = Regex("""^\s*(\d+)\s*[.|)]?\s*\|\s*(vehicle|business|home|unsure)\s*\|\s*(.+?)\s*$""", RegexOption.IGNORE_CASE)

    fun parseSecondOpinion(text: String, count: Int): Map<Int, Pair<Verdict, String>> = text.lines().mapNotNull { line ->
        val m = OPINION.find(line) ?: return@mapNotNull null
        val n = m.groupValues[1].toInt().takeIf { it in 1..count } ?: return@mapNotNull null
        n to (Verdict.valueOf(m.groupValues[2].uppercase()) to m.groupValues[3].take(100))
    }.toMap()

    // --- 6. Police activity summary ---

    fun policeFacts(
        calls: List<PoliceData.LiveCall>,
        spots: List<PoliceData.Hotspot>,
        distance: (Double, Double) -> Double,
        limit: Int = 25,
    ): List<String> {
        val callLines = calls.sortedBy { distance(it.lat, it.lon) }.take(limit).map { c ->
            listOfNotNull(
                "live call", c.type, c.status?.let { "status $it" }, c.time?.let { "at $it" }, c.address,
                formatShortDistance(distance(c.lat, c.lon)) + " away",
            ).joinToString(" | ")
        }
        val spotLines = spots.groupBy { it.kind }.map { (kind, list) ->
            val busiest = list.maxBy { it.count }
            val what = when (kind) { "crashes" -> "crash"; "crime" -> "crime"; else -> "traffic-stop" }
            "${list.size} $what hotspots nearby; busiest has ${busiest.count} ${busiest.what} ${busiest.period}" +
                (busiest.peak?.let { ", mostly $it" } ?: "") + ", " + formatShortDistance(distance(busiest.lat, busiest.lon)) + " away"
        }
        return callLines + spotLines
    }

    fun policeSummary(facts: List<String>, area: String): String = buildString {
        appendLine(
            "Summarize police activity from a city's public data in 2 to 4 short sentences of plain English: what kinds of " +
                "calls are happening now and where, then any hotspot pattern worth knowing. Use only the facts given, " +
                "no advice, and don't repeat street addresses more than needed."
        )
        appendLine("Area: $area.")
        appendLine()
        if (facts.isEmpty()) appendLine("(no calls or hotspots)") else facts.forEach { appendLine("- $it") }
    }
}
