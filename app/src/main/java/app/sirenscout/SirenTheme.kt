package app.sirenscout

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** The themes people can pick in Settings > Appearance. */
enum class ThemeChoice(val label: String, val note: String) {
    NAVY("Navy", "Dark blue, the default"),
    WALLPAPER("Match wallpaper", "Your phone's wallpaper colours (Android 12 and newer)"),
    MIDNIGHT("Midnight", "Pure black with dimmer colours, for night driving"),
    DAYLIGHT("Daylight", "Light, readable in bright sun"),
    CONTRAST("High contrast", "Black, white and yellow with strong outlines"),
    AUTO("Auto day / night", "Daylight while the sun is up, Midnight after dark"),
}

/**
 * Colours beyond Material's scheme: the status card, tiles behind device icons, muted text and
 * warnings. Alert colours (police red, other-alert amber) stay the same in every theme so they
 * always mean the same thing.
 */
@Immutable
data class SirenColors(
    val isLight: Boolean,
    val muted: Color,
    val warn: Color,
    val good: Color,
    /** "All quiet" card. */
    val quietBg: Color, val quietBorder: Color, val quietIcon: Color, val quietTick: Color, val quietTitle: Color, val quietText: Color,
    val quietChip: Color, val quietChipText: Color,
    /** Thick outlines in high contrast; null = none. */
    val panelBorder: Color?,
    val navBg: Color,
)

val LocalSirenColors = compositionLocalOf { navyExtras }

/** Shorthand for the extra colours: `SirenTheme.colors.muted`. */
object SirenTheme {
    val colors: SirenColors @Composable get() = LocalSirenColors.current
    /** Bumped when the theme setting changes, so the app redraws in the new one. */
    val changed = MutableStateFlow(0)
}

/** Secondary text, readable in every theme (replaces the old fixed grey). */
val Muted: Color @Composable get() = LocalSirenColors.current.muted
/** Warning text (amber on dark themes, a dark amber on Daylight). */
val Warn: Color @Composable get() = LocalSirenColors.current.warn
/** "Good" text (green on dark themes, darker green on Daylight). */
val Good: Color @Composable get() = LocalSirenColors.current.good

private val navyScheme = darkColorScheme(
    primary = Color(0xFF8FB4FF), onPrimary = Color(0xFF0B1B3D), primaryContainer = Color(0xFF2A3A57), onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF9FB3D6), onSecondary = Color(0xFF0E1420), secondaryContainer = Color(0xFF2A3A57), onSecondaryContainer = Color(0xFFE8EDF5),
    background = Color(0xFF0E1420), onBackground = Color(0xFFE8EDF5),
    surface = Color(0xFF0E1420), onSurface = Color(0xFFE8EDF5),
    surfaceVariant = Color(0xFF172033), onSurfaceVariant = Color(0xFFAAB5C8),
    surfaceContainer = Color(0xFF172033), surfaceContainerHigh = Color(0xFF1E2A40), surfaceContainerHighest = Color(0xFF26324A),
    surfaceContainerLow = Color(0xFF131B2B), surfaceContainerLowest = Color(0xFF0B101A),
    outline = Color(0xFF3A4A66), outlineVariant = Color(0xFF26324A),
    error = Color(0xFFFF8A8E), onError = Color(0xFF3A0A0C),
)
private val navyExtras = SirenColors(
    isLight = false, muted = Color(0xFFAAB5C8), warn = Color(0xFFFFB300), good = Color(0xFF66BB6A),
    quietBg = Color(0xFF12301F), quietBorder = Color(0xFF1F5A38), quietIcon = Color(0xFF2FBF71), quietTick = Color(0xFF0E1420),
    quietTitle = Color(0xFFE8EDF5), quietText = Color(0xFFA9C9B6), quietChip = Color(0xFF173D28), quietChipText = Color(0xFFCDE8D8),
    panelBorder = null, navBg = Color(0xFF121A2A),
)

private val purpleScheme = darkColorScheme()
private val purpleExtras = navyExtras.copy(muted = Color(0xFFCAC4D0), quietTick = Color(0xFF141218), navBg = Color(0xFF1D1B20))

private val midnightScheme = darkColorScheme(
    primary = Color(0xFF9EBDFF), onPrimary = Color(0xFF0A1630), primaryContainer = Color(0xFF26262B), onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFA8B0C0), secondaryContainer = Color(0xFF26262B), onSecondaryContainer = Color(0xFFEDEDED),
    background = Color(0xFF000000), onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF000000), onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF0E0E10), onSurfaceVariant = Color(0xFFA3A3AB),
    surfaceContainer = Color(0xFF0E0E10), surfaceContainerHigh = Color(0xFF161619), surfaceContainerHighest = Color(0xFF1F1F23),
    surfaceContainerLow = Color(0xFF08080A), surfaceContainerLowest = Color(0xFF000000),
    outline = Color(0xFF34343A), outlineVariant = Color(0xFF222226),
)
private val midnightExtras = SirenColors(
    isLight = false, muted = Color(0xFFA3A3AB), warn = Color(0xFFE89A1C), good = Color(0xFF5BAE60),
    quietBg = Color(0xFF061A0D), quietBorder = Color(0xFF123D22), quietIcon = Color(0xFF27A862), quietTick = Color(0xFF000000),
    quietTitle = Color(0xFFEDEDED), quietText = Color(0xFF9CC2AB), quietChip = Color(0xFF0C2916), quietChipText = Color(0xFFC3DFCC),
    panelBorder = null, navBg = Color(0xFF000000),
)

private val daylightScheme = lightColorScheme(
    primary = Color(0xFF2457D6), onPrimary = Color(0xFFFFFFFF), primaryContainer = Color(0xFFDCE6FF), onPrimaryContainer = Color(0xFF0B1F57),
    secondary = Color(0xFF475569), secondaryContainer = Color(0xFFE2E8F0), onSecondaryContainer = Color(0xFF111827),
    background = Color(0xFFF4F6FA), onBackground = Color(0xFF111827),
    surface = Color(0xFFF4F6FA), onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFFFFFFF), onSurfaceVariant = Color(0xFF4B5563),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF0F3F8), surfaceContainerHighest = Color(0xFFE6EBF2),
    surfaceContainerLow = Color(0xFFFFFFFF), surfaceContainerLowest = Color(0xFFFFFFFF),
    outline = Color(0xFFB8C2D3), outlineVariant = Color(0xFFD6DCE6),
    error = Color(0xFFC62828),
)
private val daylightExtras = SirenColors(
    isLight = true, muted = Color(0xFF4B5563), warn = Color(0xFF8A5A00), good = Color(0xFF1E7A43),
    quietBg = Color(0xFFE7F6EC), quietBorder = Color(0xFFA9DDBC), quietIcon = Color(0xFF1E8E4F), quietTick = Color(0xFFFFFFFF),
    quietTitle = Color(0xFF0F3D24), quietText = Color(0xFF2F5E43), quietChip = Color(0xFFCDEBD8), quietChipText = Color(0xFF1E4D33),
    panelBorder = Color(0xFFE3E8F0), navBg = Color(0xFFFFFFFF),
)

private val contrastScheme = darkColorScheme(
    primary = Color(0xFFFFD400), onPrimary = Color(0xFF000000), primaryContainer = Color(0xFFFFD400), onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFFFFFFFF), onSecondary = Color(0xFF000000), secondaryContainer = Color(0xFFFFD400), onSecondaryContainer = Color(0xFF000000),
    background = Color(0xFF000000), onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000), onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF000000), onSurfaceVariant = Color(0xFFE6E6E6),
    surfaceContainer = Color(0xFF000000), surfaceContainerHigh = Color(0xFF0A0A0A), surfaceContainerHighest = Color(0xFF141414),
    surfaceContainerLow = Color(0xFF000000), surfaceContainerLowest = Color(0xFF000000),
    outline = Color(0xFFFFFFFF), outlineVariant = Color(0xFFFFFFFF),
    error = Color(0xFFFF5A5F), onError = Color(0xFF000000),
)
private val contrastExtras = SirenColors(
    isLight = false, muted = Color(0xFFE6E6E6), warn = Color(0xFFFFD400), good = Color(0xFF00E676),
    quietBg = Color(0xFF000000), quietBorder = Color(0xFF00E676), quietIcon = Color(0xFF00E676), quietTick = Color(0xFF000000),
    quietTitle = Color(0xFFFFFFFF), quietText = Color(0xFFFFFFFF), quietChip = Color(0xFF00E676), quietChipText = Color(0xFF000000),
    panelBorder = Color(0xFFFFFFFF), navBg = Color(0xFF000000),
)

/** The theme to draw right now: AUTO becomes DAYLIGHT or MIDNIGHT by the sun. */
fun resolvedTheme(choice: ThemeChoice, daytime: Boolean) = when (choice) {
    ThemeChoice.AUTO -> if (daytime) ThemeChoice.DAYLIGHT else ThemeChoice.MIDNIGHT
    else -> choice
}

private fun schemeFor(context: Context, theme: ThemeChoice): Pair<ColorScheme, SirenColors> = when (theme) {
    ThemeChoice.WALLPAPER ->
        (if (Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(context) else purpleScheme).let { s ->
            s to purpleExtras.copy(muted = s.onSurfaceVariant, quietTick = s.background, navBg = s.surfaceContainer)
        }
    ThemeChoice.MIDNIGHT -> midnightScheme to midnightExtras
    ThemeChoice.DAYLIGHT -> daylightScheme to daylightExtras
    ThemeChoice.CONTRAST -> contrastScheme to contrastExtras
    else -> navyScheme to navyExtras
}

/** Siren's theme around the whole app; follows Settings > Appearance, and the sun for Auto. */
@Composable
fun SirenThemeHost(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val version by SirenTheme.changed.collectAsStateWithLifecycle()
    val choice = remember(version) { Prefs(context).theme }
    var daytime by remember { mutableStateOf(Sun.isDaytime(context)) }
    if (choice == ThemeChoice.AUTO) LaunchedEffect(Unit) {
        while (true) { daytime = Sun.isDaytime(context); delay(60_000) }
    }
    val (scheme, extras) = schemeFor(context, resolvedTheme(choice, daytime))
    // Dark status- and navigation-bar icons on the light theme, light ones on the dark themes.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = extras.isLight
                isAppearanceLightNavigationBars = extras.isLight
            }
        }
    }
    CompositionLocalProvider(LocalSirenColors provides extras) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Sunrise and sunset from the phone's last known place (NOAA's simple formula); 7 AM to 7 PM without one. */
object Sun {
    fun isDaytime(context: Context, now: java.time.ZonedDateTime = java.time.ZonedDateTime.now()): Boolean {
        val loc = lastKnownLocation(context)
        val hours = loc?.let { riseSet(it.latitude, it.longitude, now) }
        val h = now.hour + now.minute / 60.0
        return if (hours == null) h in 7.0..19.0 else h in hours.first..hours.second
    }

    /** Local sunrise and sunset in hours (e.g. 6.75, 17.2), or null in polar day / night. */
    internal fun riseSet(lat: Double, lon: Double, day: java.time.ZonedDateTime): Pair<Double, Double>? {
        val n = day.dayOfYear
        val gamma = 2 * Math.PI / 365 * (n - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * Math.cos(gamma) - 0.032077 * Math.sin(gamma) -
            0.014615 * Math.cos(2 * gamma) - 0.040849 * Math.sin(2 * gamma))
        val decl = 0.006918 - 0.399912 * Math.cos(gamma) + 0.070257 * Math.sin(gamma) - 0.006758 * Math.cos(2 * gamma) +
            0.000907 * Math.sin(2 * gamma) - 0.002697 * Math.cos(3 * gamma) + 0.00148 * Math.sin(3 * gamma)
        val latR = Math.toRadians(lat)
        val cosHa = Math.cos(Math.toRadians(90.833)) / (Math.cos(latR) * Math.cos(decl)) - Math.tan(latR) * Math.tan(decl)
        if (cosHa < -1 || cosHa > 1) return null
        val ha = Math.toDegrees(Math.acos(cosHa))
        val offsetMin = day.offset.totalSeconds / 60.0
        val noon = 720 - 4 * lon - eqTime + offsetMin
        return (noon - 4 * ha) / 60.0 to (noon + 4 * ha) / 60.0
    }
}
