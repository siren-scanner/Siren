package app.sirenscout

/**
 * The headline over what's alerting right now (main screen banner, map bar, car display). Only
 * police, fire / EMS, fleet gear and public-safety radio are "emergency equipment" and get the red
 * banner; camera glasses, skimmers and surveillance get their own wording in their own color.
 */
object AlertHeadline {
    private val EMERGENCY = setOf(Category.POLICE, Category.FIRE_EMS, Category.FLEET, Category.RADIO)

    fun isEmergency(c: Category?) = c in EMERGENCY

    /** What the headline is about: the strongest emergency gear, else the strongest of the rest. */
    fun lead(active: Collection<Detection>): Detection? =
        active.filter { isEmergency(it.signature?.category) }.maxByOrNull { it.rssi } ?: active.maxByOrNull { it.rssi }

    fun title(active: Collection<Detection>): String? {
        val lead = lead(active) ?: return null
        val cat = lead.signature?.category
        if (isEmergency(cat)) return "Emergency equipment nearby (${active.count { isEmergency(it.signature?.category) }})"
        val same = active.count { it.signature?.category == cat }
        val what = when (cat) {
            Category.GLASSES -> if (same > 1) "Camera glasses nearby ($same)" else "Camera glasses nearby"
            Category.SKIMMER -> if (same > 1) "Possible card skimmers nearby ($same)" else "Possible card skimmer nearby"
            Category.SURVEILLANCE -> "Surveillance nearby" + if (same > 1) " ($same)" else ""
            Category.TRACKER -> "Tracker nearby"
            else -> "${cat?.label ?: "Device"} nearby"
        }
        return what
    }

    /** "Also: camera glasses" under an emergency headline, for the other kinds alerting too. */
    fun others(active: Collection<Detection>): String? {
        val lead = lead(active) ?: return null
        if (!isEmergency(lead.signature?.category)) return null
        val rest = active.mapNotNull { it.signature?.category }.filterNot(::isEmergency).distinct()
        return rest.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Also: ") { it.label.lowercase() }
    }
}
