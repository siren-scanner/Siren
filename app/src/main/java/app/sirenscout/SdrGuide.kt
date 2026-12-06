package app.sirenscout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Settings > Aircraft, drones & radio > Setup guide: how to connect an RTL-SDR dongle, which
 * antenna length and position hear what Siren listens for (police and fire radios on 799-824 MHz,
 * tire sensors on 315 MHz), with drawn diagrams.
 */
@Composable
fun SdrGuideDialog(onClose: () -> Unit) {
    FullScreenPage(onDismiss = onClose) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.padding(start = 4.dp, top = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(UiIcons.back, contentDescription = "Back") }
                    Text("Radio receiver setup", style = MaterialTheme.typography.titleLarge)
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Para(
                        "With an RTL-SDR dongle Siren listens for two things a phone's own radios can't hear: police and fire " +
                            "radios transmitting near you (799-824 MHz), and the tire sensors of the cars around you (315 MHz), " +
                            "which lets it notice the same car following you, even an unmarked one. It only listens: it never " +
                            "transmits and doesn't decode what's said.",
                    )

                    Step(1, "Hook it up")
                    Diagram(150) { m -> chain(m) }
                    Bullets(
                        "Screw the antenna cable onto the dongle's SMA socket (finger-tight).",
                        "Plug the dongle into the phone with a USB-C OTG adapter or cable. A 1 m USB extension between them helps: " +
                            "phones and their chargers make radio noise, and the dongle hears better a little way off.",
                        "Android asks whether Siren may use the USB device: tap OK (and \"Always\" if offered).",
                    )

                    Step(2, "Set the antenna length")
                    Para(
                        "An antenna hears best when each arm is a quarter of the wavelength. Siren's three jobs need different lengths, " +
                            "so pick by what matters most to you. With the RTL-SDR Blog dipole kit: the short telescopic arms for " +
                            "police radios and aircraft, the long arms fully pushed in for tire sensors.",
                    )
                    Diagram(230) { m -> dipoles(m) }
                    Bullets(
                        "Police and fire radios (799-824 MHz): each arm about 8.8 cm (3.5 in).",
                        "Aircraft from the dongle (1090 MHz ADS-B): each arm about 6.9 cm (2.7 in).",
                        "Tire sensors (315 MHz): each arm about 22.6 cm (8.9 in).",
                        "Not sure? Use 8.8 cm. Aircraft at 1090 MHz and tire sensors of cars beside you are still heard, just over a shorter range. " +
                            "If you mostly want aircraft with no internet, use 6.9 cm.",
                        "A wideband scanner antenna covers all three without changing anything.",
                    )

                    Step(3, "Stand it upright")
                    Para("Police radios and car antennas stand vertically, so their signals do too. Match them: an antenna lying flat loses most of the signal.")
                    Diagram(150) { m -> orientation(m) }

                    Step(4, "Put it where it can see out")
                    Para("Metal blocks radio. The car's body, tinted or heated glass and your own body all cut the signal, so get the antenna up and outside if you can.")
                    Diagram(190) { m -> carPlacement(m) }
                    Bullets(
                        "Best: on the roof. With a magnetic base on a metal roof, use one arm only (8.8 cm whip): the roof acts as the other half.",
                        "Good: high on the rear or side window, upright, with the suction mount. Keep it off metal trim and away from the phone.",
                        "Poor: inside low down (cup holder, glovebox, floor). Fine for testing at home, not for the road.",
                    )

                    Step(5, "Settings and a first test")
                    Bullets(
                        "Settings > Aircraft, drones & radio: turn on RF monitoring (Auto-optimize turns it on by itself when the dongle is plugged in).",
                        "Band watch: leave 700 MHz public safety and 800 MHz public-safety channels on. The 800 MHz shared band adds county systems but also utilities and businesses.",
                        "Turn on Tire sensors to spot a car following you. Your own car's sensors are learned after two drives.",
                        "Alert level: start at 15 dB. Raise it if distant radio traffic keeps setting it off.",
                        "Press Start. The scan status should show the radio running; tap the green card for details.",
                        "Gain: leave the default. Near big radio towers, if it alerts all the time, lower it to around 20 dB.",
                    )

                    Step(6, "If something's wrong")
                    Bullets(
                        "\"No dongle\": try another OTG adapter or cable, and check the phone allows USB devices (some phones have an OTG switch in Settings).",
                        "Nothing is ever heard: check the antenna is upright, the right length and not inside a metal space; try it outside the car.",
                        "Alerts all the time: raise the alert level, lower the gain, or turn off the 800 MHz shared band.",
                        "The dongle gets warm: normal, especially the RTL-SDR Blog V4. Let it breathe.",
                        "Battery drains faster: the dongle draws power from the phone. Keep the phone charging in the car.",
                    )
                    Card {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("A note on the law", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Siren only measures how strong a transmission is; it doesn't play or decode police audio. A few states " +
                                    "restrict police scanners in vehicles, so check your state's rules if you're unsure.",
                                style = MaterialTheme.typography.bodySmall, color = Muted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step(n: Int, title: String) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(
            "$n", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold,
            modifier = Modifier.background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 2.dp),
        )
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
private fun Para(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Bullets(vararg items: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { Row { Text("•  ", style = MaterialTheme.typography.bodyMedium); Text(it, style = MaterialTheme.typography.bodyMedium) } }
    }
}

/** Colours for the drawings, from the current theme. */
private class Ink(val line: Color, val text: Color, val muted: Color, val accent: Color, val good: Color, val bad: Color, val panel: Color)

@Composable
private fun Diagram(heightDp: Int, draw: DrawScope.(Pair<TextMeasurer, Ink>) -> Unit) {
    val m = rememberTextMeasurer()
    val ink = Ink(
        line = MaterialTheme.colorScheme.onSurface, text = MaterialTheme.colorScheme.onSurface, muted = Muted,
        accent = MaterialTheme.colorScheme.primary, good = Good, bad = MaterialTheme.colorScheme.error,
        panel = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
    Canvas(
        Modifier.fillMaxWidth().height(heightDp.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp)),
    ) { draw(m to ink) }
}

private fun DrawScope.label(m: TextMeasurer, text: String, at: Offset, color: Color, size: Int = 12, bold: Boolean = false, center: Boolean = true) {
    val layout = m.measure(text, TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))
    val x = if (center) at.x - layout.size.width / 2f else at.x
    drawText(layout, topLeft = Offset(x, at.y - layout.size.height / 2f))
}

/** Phone -> OTG -> dongle -> cable -> antenna. */
private fun DrawScope.chain(p: Pair<TextMeasurer, Ink>) {
    val (m, k) = p
    val w = size.width; val h = size.height; val cy = h * 0.45f
    val st = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    // Phone
    val px = w * 0.05f; val pw = w * 0.14f; val ph = h * 0.62f
    drawRoundRect(k.line, Offset(px, cy - ph / 2), Size(pw, ph), CornerRadius(12f), style = st)
    label(m, "Phone", Offset(px + pw / 2, cy + ph / 2 + 16.dp.toPx()), k.text)
    // OTG + extension cable
    val dx = w * 0.42f
    drawLine(k.line, Offset(px + pw, cy), Offset(dx, cy), strokeWidth = 3.dp.toPx())
    label(m, "USB-C OTG", Offset((px + pw + dx) / 2, cy - 14.dp.toPx()), k.muted, 11)
    label(m, "(+ 1 m extension)", Offset((px + pw + dx) / 2, cy + 14.dp.toPx()), k.muted, 11)
    // Dongle
    val dw = w * 0.2f; val dh = h * 0.22f
    drawRoundRect(k.accent, Offset(dx, cy - dh / 2), Size(dw, dh), CornerRadius(10f))
    label(m, "RTL-SDR", Offset(dx + dw / 2, cy), Color.White, 12, bold = true)
    label(m, "dongle", Offset(dx + dw / 2, cy + dh / 2 + 14.dp.toPx()), k.text)
    // Coax, wavy
    val ax = w * 0.86f
    val coax = Path().apply {
        moveTo(dx + dw, cy)
        cubicTo(dx + dw + (ax - dx - dw) * 0.3f, cy - h * 0.25f, dx + dw + (ax - dx - dw) * 0.6f, cy + h * 0.25f, ax, cy)
    }
    drawPath(coax, k.line, style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))))
    label(m, "SMA cable", Offset((dx + dw + ax) / 2, h * 0.12f), k.muted, 11)
    // Antenna (vertical dipole)
    drawLine(k.good, Offset(ax, cy - 6.dp.toPx()), Offset(ax, h * 0.08f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    drawLine(k.good, Offset(ax, cy + 6.dp.toPx()), Offset(ax, h * 0.82f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(k.line, 5.dp.toPx(), Offset(ax, cy))
    label(m, "Antenna", Offset(ax, h * 0.93f), k.text)
}

/** Two dipoles with their arm lengths. */
private fun DrawScope.dipoles(p: Pair<TextMeasurer, Ink>) {
    val (m, k) = p
    val w = size.width; val h = size.height
    val top = h * 0.14f; val bottom = h * 0.86f
    fun dipole(cx: Float, armFrac: Float, title: String, sub: String, len: String) {
        val cy = (top + bottom) / 2
        val arm = (bottom - top) / 2 * armFrac
        drawLine(k.good, Offset(cx, cy - 5.dp.toPx()), Offset(cx, cy - arm), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(k.good, Offset(cx, cy + 5.dp.toPx()), Offset(cx, cy + arm), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
        drawRect(k.line, Offset(cx - 9.dp.toPx(), cy - 5.dp.toPx()), Size(18.dp.toPx(), 10.dp.toPx()))
        // Dimension marks for the top arm
        val dimX = cx + 18.dp.toPx()
        drawLine(k.muted, Offset(dimX, cy - 5.dp.toPx()), Offset(dimX, cy - arm), strokeWidth = 1.5.dp.toPx())
        drawLine(k.muted, Offset(dimX - 5.dp.toPx(), cy - arm), Offset(dimX + 5.dp.toPx(), cy - arm), strokeWidth = 1.5.dp.toPx())
        drawLine(k.muted, Offset(dimX - 5.dp.toPx(), cy - 5.dp.toPx()), Offset(dimX + 5.dp.toPx(), cy - 5.dp.toPx()), strokeWidth = 1.5.dp.toPx())
        label(m, len, Offset(dimX + 8.dp.toPx(), cy - arm / 2), k.text, 13, bold = true, center = false)
        label(m, "same", Offset(dimX + 8.dp.toPx(), cy + arm / 2), k.muted, 11, center = false)
        label(m, title, Offset(cx + 20.dp.toPx(), top - 14.dp.toPx() + 4.dp.toPx()), k.text, 12, bold = true)
        label(m, sub, Offset(cx + 20.dp.toPx(), bottom + 12.dp.toPx()), k.muted, 11)
    }
    // Drawn to scale against each other: 8.8 cm, 6.9 cm and 22.6 cm.
    dipole(w * 0.10f, 8.8f / 22.6f, "Police radios", "799-824 MHz", "8.8 cm")
    dipole(w * 0.40f, 6.9f / 22.6f, "Aircraft", "1090 MHz", "6.9 cm")
    dipole(w * 0.70f, 1f, "Tire sensors", "315 MHz", "22.6 cm")
}

/** Upright (right) vs flat (wrong). */
private fun DrawScope.orientation(p: Pair<TextMeasurer, Ink>) {
    val (m, k) = p
    val w = size.width; val h = size.height; val cy = h * 0.45f
    val arm = h * 0.3f
    val gx = w * 0.27f
    drawLine(k.good, Offset(gx, cy - arm), Offset(gx, cy + arm), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
    label(m, "✓ Upright", Offset(gx, h * 0.9f), k.good, 14, bold = true)
    val bx = w * 0.73f
    drawLine(k.bad, Offset(bx - arm, cy), Offset(bx + arm, cy), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
    label(m, "✗ Lying flat", Offset(bx, h * 0.9f), k.bad, 14, bold = true)
    // Little radio waves coming in vertically polarised on the left side
    for (i in 0..2) {
        val x = w * 0.05f + i * 10.dp.toPx()
        drawLine(k.muted, Offset(x, cy - 14.dp.toPx()), Offset(x, cy + 14.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** Car side view with best / good / poor spots. */
private fun DrawScope.carPlacement(p: Pair<TextMeasurer, Ink>) {
    val (m, k) = p
    val w = size.width; val h = size.height
    val base = h * 0.72f
    val body = Path().apply {
        moveTo(w * 0.08f, base)
        lineTo(w * 0.08f, base - h * 0.16f)
        lineTo(w * 0.24f, base - h * 0.2f)
        lineTo(w * 0.36f, base - h * 0.42f)
        lineTo(w * 0.66f, base - h * 0.42f)
        lineTo(w * 0.8f, base - h * 0.2f)
        lineTo(w * 0.92f, base - h * 0.17f)
        lineTo(w * 0.92f, base)
        close()
    }
    drawPath(body, k.panel)
    drawPath(body, k.line, style = Stroke(width = 2.5.dp.toPx()))
    // Windows
    val glass = Path().apply {
        moveTo(w * 0.38f, base - h * 0.39f); lineTo(w * 0.64f, base - h * 0.39f); lineTo(w * 0.75f, base - h * 0.22f); lineTo(w * 0.28f, base - h * 0.22f); close()
    }
    drawPath(glass, k.muted.copy(alpha = 0.35f))
    // Wheels
    drawCircle(k.line, h * 0.09f, Offset(w * 0.25f, base))
    drawCircle(k.line, h * 0.09f, Offset(w * 0.76f, base))
    // Best: roof whip
    val rx = w * 0.5f; val roofY = base - h * 0.42f
    drawLine(k.good, Offset(rx, roofY), Offset(rx, roofY - h * 0.2f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    label(m, "Best: roof", Offset(rx, roofY - h * 0.27f), k.good, 12, bold = true)
    // Good: rear window, upright
    val gx = w * 0.69f; val gy = base - h * 0.32f
    drawLine(k.accent, Offset(gx, gy - h * 0.06f), Offset(gx, gy + h * 0.06f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    label(m, "Good: rear window", Offset(w * 0.8f, gy - h * 0.13f), k.accent, 12, bold = true)
    // Poor: low inside
    val px = w * 0.45f; val py = base - h * 0.08f
    drawCircle(k.bad, 6.dp.toPx(), Offset(px, py))
    label(m, "Poor: low inside", Offset(px, base + h * 0.2f), k.bad, 12, bold = true)
}
