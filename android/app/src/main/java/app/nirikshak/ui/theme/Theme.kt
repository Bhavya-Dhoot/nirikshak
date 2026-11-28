package app.nirikshak.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle

object NkColors {
    val Pass = Color(0xFF15803D)
    val Fail = Color(0xFFB91C1C)
    val Review = Color(0xFFB45309)
    val OnDevice = Color(0xFF047857)
    val Cloud = Color(0xFF1D4ED8)
    val CloudNoLocal = Color(0xFF475569)
    val Queued = Color(0xFFB45309)
    val Ink = Color(0xFF0F172A)
    val Surface = Color(0xFFF8FAFC)
    val InkRaised = Color(0xFF1E293B)
    val InkMuted = Color(0xFF94A3B8)
}

private val Dark = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = NkColors.Ink,
    background = NkColors.Ink,
    onBackground = NkColors.Surface,
    surface = NkColors.Ink,
    onSurface = NkColors.Surface,
    surfaceVariant = NkColors.InkRaised,
    onSurfaceVariant = Color(0xFFCBD5E1),
    surfaceContainer = Color(0xFF172033),
    surfaceContainerHigh = NkColors.InkRaised,
    outline = Color(0xFF64748B),
    error = Color(0xFFF87171),
)

private val Light = lightColorScheme(
    primary = NkColors.Cloud,
    onPrimary = Color.White,
    background = NkColors.Surface,
    onBackground = NkColors.Ink,
    surface = NkColors.Surface,
    onSurface = NkColors.Ink,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF334155),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFE2E8F0),
    outline = Color(0xFF94A3B8),
    error = NkColors.Fail,
)

private fun TextStyle.tnum() = copy(fontFeatureSettings = "tnum")

private fun tabularTypography(): Typography {
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.tnum(), displayMedium = d.displayMedium.tnum(), displaySmall = d.displaySmall.tnum(),
        headlineLarge = d.headlineLarge.tnum(), headlineMedium = d.headlineMedium.tnum(), headlineSmall = d.headlineSmall.tnum(),
        titleLarge = d.titleLarge.tnum(), titleMedium = d.titleMedium.tnum(), titleSmall = d.titleSmall.tnum(),
        bodyLarge = d.bodyLarge.tnum(), bodyMedium = d.bodyMedium.tnum(), bodySmall = d.bodySmall.tnum(),
        labelLarge = d.labelLarge.tnum(), labelMedium = d.labelMedium.tnum(), labelSmall = d.labelSmall.tnum(),
    )
}

/** Dark is the default (dim factory floors); light is a user choice. */
@Composable
fun NirikshakTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = tabularTypography(), content = content)
}
