package app.sirenscout

/**
 * Wi-Fi Protected Setup (WPS) details from a network's beacon: many routers, streaming sticks,
 * TVs and printers say who made them and which model they are here, even when the network itself
 * is hidden (no name). Found in the vendor-specific element (id 221) with the Microsoft OUI
 * 00:50:F2 and type 4; inside are type-length-value attributes.
 */
data class Wps(val manufacturer: String?, val model: String?, val modelNumber: String?, val deviceName: String?) {
    /** "Roku Express 3930", "eero Pro 6", or the device name when that's all there is. */
    val modelText: String? get() =
        listOfNotNull(model, modelNumber?.takeIf { n -> model == null || !model.contains(n, ignoreCase = true) })
            .joinToString(" ").ifBlank { null } ?: deviceName

    companion object {
        private const val MANUFACTURER = 0x1021
        private const val MODEL_NAME = 0x1023
        private const val MODEL_NUMBER = 0x1024
        private const val DEVICE_NAME = 0x1011

        /** Placeholder values some firmware leaves in. */
        private val JUNK = Regex("^(0+|1234\\w*|default|unknown|none|n/?a|manufacturer|model( name)?|wps|ap|router|-)$", RegexOption.IGNORE_CASE)

        /** WPS details from one vendor-specific element's bytes (after the id and length), or null. */
        fun parse(element: ByteArray): Wps? {
            if (element.size < 4) return null
            if (element[0] != 0x00.toByte() || element[1] != 0x50.toByte() || element[2] != 0xF2.toByte() || element[3] != 0x04.toByte()) return null
            var manufacturer: String? = null; var model: String? = null; var number: String? = null; var device: String? = null
            var i = 4
            while (i + 4 <= element.size) {
                val type = ((element[i].toInt() and 0xFF) shl 8) or (element[i + 1].toInt() and 0xFF)
                val len = ((element[i + 2].toInt() and 0xFF) shl 8) or (element[i + 3].toInt() and 0xFF)
                val start = i + 4
                if (start + len > element.size) break
                fun text() = String(element, start, len, Charsets.UTF_8).replace(Regex("[\\u0000-\\u001F]"), "").trim()
                    .takeIf { it.isNotEmpty() && !JUNK.matches(it) }?.take(40)
                when (type) {
                    MANUFACTURER -> manufacturer = text()
                    MODEL_NAME -> model = text()
                    MODEL_NUMBER -> number = text()
                    DEVICE_NAME -> device = text()
                }
                i = start + len
            }
            return Wps(manufacturer, model, number, device).takeIf { listOfNotNull(manufacturer, model, number, device).isNotEmpty() }
        }
    }
}
