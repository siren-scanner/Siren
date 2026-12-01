package app.sirenscout

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Line icons for the app's screens (24-unit outlines, drawn in the current text colour by
 * [androidx.compose.material3.Icon]). Kept here instead of a Material icons library so the app
 * stays small.
 */
object UiIcons {
    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r},${cy}a$r,$r 0 1,0 ${2 * r},0a$r,$r 0 1,0 ${-2 * r},0"
    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float = 0f) =
        if (rx == 0f) "M$x,${y}h${w}v${h}h${-w}z"
        else "M${x + rx},${y}h${w - 2 * rx}a$rx,$rx 0 0 1 $rx,${rx}v${h - 2 * rx}a$rx,$rx 0 0 1 ${-rx},${rx}h${-(w - 2 * rx)}a$rx,$rx 0 0 1 ${-rx},${-rx}v${-(h - 2 * rx)}a$rx,$rx 0 0 1 $rx,${-rx}z"

    private fun build(name: String, vararg paths: String, stroke: Float = 2f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (d in paths) addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    val nearby by lazy { build("nearby", circle(12f, 12f, 2f), "M16.2,7.8a6,6 0 0 1 0,8.4", "M7.8,16.2a6,6 0 0 1 0,-8.4", "M19,5a10,10 0 0 1 0,14", "M5,19A10,10 0 0 1 5,5") }
    val history by lazy { build("history", circle(12f, 12f, 9f), "M12,7v5l3,2") }
    val map by lazy { build("map", "M9,4L3,6v14l6,-2l6,2l6,-2V4l-6,2z", "M9,4v14", "M15,6v14") }
    val air by lazy { build("air", "M2,16l20,-6l-20,-6l4,6z", "M6,10h8") }
    val settings by lazy { build("settings", circle(12f, 12f, 3f), "M12,2v3", "M12,19v3", "M4.9,4.9l2.1,2.1", "M17,17l2.1,2.1", "M2,12h3", "M19,12h3", "M4.9,19.1L7,17", "M17,7l2.1,-2.1") }
    val check by lazy { build("check", "M20,6L9,17l-5,-5", stroke = 2.5f) }
    val warning by lazy { build("warning", "M12,9v4", "M12,17h0.01", "M10.3,3.9L1.8,18a2,2 0 0 0 1.7,3h17a2,2 0 0 0 1.7,-3L13.7,3.9a2,2 0 0 0 -3.4,0z", stroke = 2.5f) }
    val pause by lazy { build("pause", rect(6f, 5f, 4f, 14f, 1f), rect(14f, 5f, 4f, 14f, 1f)) }
    val back by lazy { build("back", "M15,18l-6,-6l6,-6") }
    val chevronDown by lazy { build("down", "M6,9l6,6l6,-6") }
    val chevronRight by lazy { build("right", "M9,6l6,6l-6,6") }
    val car by lazy { build("car", "M5,17h14l-1.5,-6h-11z", circle(8f, 18f, 2f), circle(16f, 18f, 2f)) }
    val search by lazy { build("search", circle(11f, 11f, 7f), "M20,20l-3.5,-3.5") }
    val filter by lazy { build("filter", "M3,5h18", "M6,12h12", "M10,19h4") }
    val close by lazy { build("close", "M18,6L6,18", "M6,6l12,12", stroke = 2.5f) }
    val sparkle by lazy { build("sparkle", "M12,3l1.8,4.6L18,9l-4.2,1.4L12,15l-1.8,-4.6L6,9l4.2,-1.4z", "M19,15l0.8,2l2,0.8l-2,0.8l-0.8,2l-0.8,-2l-2,-0.8l2,-0.8z") }
    val bell by lazy { build("bell", "M18,8a6,6 0 0 0 -12,0c0,7 -3,9 -3,9h18s-3,-2 -3,-9", "M13.7,21a2,2 0 0 1 -3.4,0") }
    val shield by lazy { build("shield", "M12,2l8,4v6c0,5 -3.5,8.5 -8,10c-4.5,-1.5 -8,-5 -8,-10V6z") }
    val people by lazy { build("people", circle(9f, 8f, 3f), circle(17f, 10f, 2.5f), "M3,20c0,-3.3 2.7,-6 6,-6s6,2.7 6,6", "M15,15.5c2.8,-0.6 6,1 6,4.5") }
    val hidden by lazy { build("hidden", circle(12f, 12f, 9f), "M4.6,4.6l14.8,14.8") }
    val list by lazy { build("list", "M4,7h16", "M4,12h16", "M4,17h10") }
    val palette by lazy { build("palette", "M12,3a9,9 0 1 0 0,18c1.1,0 2,-0.9 2,-2c0,-0.5 -0.2,-1 -0.5,-1.3c-0.3,-0.4 -0.5,-0.8 -0.5,-1.3c0,-1.1 0.9,-2 2,-2h2.4A4.6,4.6 0 0 0 21,9.8C21,6 17,3 12,3z", circle(7.5f, 11f, 1f), circle(10f, 7f, 1f), circle(15f, 7.5f, 1f)) }

    // Kinds of device.
    val bodyCam by lazy { build("bodycam", rect(6f, 3f, 12f, 18f, 2f), circle(12f, 10f, 3f), "M10,17h4") }
    val router by lazy { build("router", rect(3f, 8f, 18f, 10f, 2f), "M7,8V6", "M17,8V6", "M7,13h0.01", "M11,13h6") }
    val plateReader by lazy { build("platereader", "M3,7h13l3,3v4H3z", circle(12f, 11f, 2f), "M8,14v5", "M5,19h6") }
    val tracker by lazy { build("tracker", circle(12f, 12f, 8f), circle(12f, 12f, 3f)) }
    val glasses by lazy { build("glasses", circle(6f, 14f, 3.5f), circle(18f, 14f, 3.5f), "M9.5,14h5", "M2.5,13L4,8h2", "M21.5,13L20,8h-2") }
    val card by lazy { build("card", rect(3f, 6f, 18f, 12f, 2f), "M3,10h18", "M7,15h4") }
    val radio by lazy { build("radio", "M8,3h8l-1,4H9z", rect(7f, 7f, 10f, 14f, 2f), "M10,11h4") }
    val medical by lazy { build("medical", rect(3f, 3f, 18f, 18f, 3f), "M12,8v8", "M8,12h8") }
    val lightBar by lazy { build("lightbar", "M5,17h14l-1.5,-6h-11z", "M9,7h6", "M12,4v3") }
    val device by lazy { build("device", rect(7f, 3f, 10f, 18f, 2f), "M11,18h2") }

    /** The icon for a device: by its match, else a plain device. */
    fun forDetection(d: Detection): ImageVector {
        val sig = d.signature ?: return device
        return when (sig.category) {
            Category.POLICE -> if (sig.id.contains("radio") || sig.id.contains("motorola-solutions") || sig.id.contains("ptt")) radio else bodyCam
            Category.FIRE_EMS -> medical
            Category.FLEET -> if (sig.id == "warning-controls") lightBar else router
            Category.RADIO -> radio
            Category.SURVEILLANCE -> plateReader
            Category.TRACKER -> tracker
            Category.GLASSES -> glasses
            Category.SKIMMER -> card
        }
    }
}
