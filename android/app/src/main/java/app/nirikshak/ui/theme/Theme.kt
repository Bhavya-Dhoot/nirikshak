package app.nirikshak.ui.theme

import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nirikshak.R

/**
 * Light values of the inference-chip colours. ChipSpec carries these constants (UiLogicTest asserts them);
 * the dark equivalents are resolved at render time through [NkPalette.chip].
 */
object NkColors {
    val Pass = Color(0xFF1E7B3A)
    val Fail = Color(0xFFC0281E)
    val Review = Color(0xFFB86A00)
    val OnDevice = Color(0xFF047857)
    val Cloud = Color(0xFF1D4ED8)
    val CloudNoLocal = Color(0xFF475569)
    val Queued = Color(0xFFB45309)
}

/** docs/BRAND.md palette tokens. */
@Immutable
class NkPalette(
    val dark: Boolean,
    val paper: Color, val paperRaised: Color, val dot: Color,
    val ink: Color, val inkSoft: Color,
    val marker1: Color, val marker2: Color, val marker3: Color,
    val highlight: Color, val highlightAlpha: Float,
    val stampPass: Color, val stampFail: Color, val stampReview: Color,
    val srcDevice: Color, val srcCloud: Color, val srcNoLocal: Color, val srcQueued: Color,
) {
    /** Maps the (light) colour a ChipSpec carries to the token for the current theme. */
    fun chip(c: Color): Color = when (c) {
        NkColors.OnDevice -> srcDevice
        NkColors.Cloud -> srcCloud
        NkColors.CloudNoLocal -> srcNoLocal
        NkColors.Queued -> srcQueued
        else -> c
    }
}

val NkLight = NkPalette(
    dark = false,
    paper = Color(0xFFFBF8F1), paperRaised = Color(0xFFFFFDF8), dot = Color(0xFFD9D3C7),
    ink = Color(0xFF1C1B19), inkSoft = Color(0xFF55524C),
    marker1 = Color(0xFFECE8DF), marker2 = Color(0xFFD3CEC4), marker3 = Color(0xFFA39E94),
    highlight = Color(0xFFFFE14D), highlightAlpha = 0.85f,
    stampPass = Color(0xFF1E7B3A), stampFail = Color(0xFFC0281E), stampReview = Color(0xFFB86A00),
    srcDevice = Color(0xFF047857), srcCloud = Color(0xFF1D4ED8), srcNoLocal = Color(0xFF475569), srcQueued = Color(0xFFB45309),
)

val NkDark = NkPalette(
    dark = true,
    paper = Color(0xFF1F1E1C), paperRaised = Color(0xFF2A2926), dot = Color(0xFF3A3833),
    ink = Color(0xFFF2EEE6), inkSoft = Color(0xFFB9B4AA),
    marker1 = Color(0xFF34322E), marker2 = Color(0xFF45423D), marker3 = Color(0xFF6A665E),
    highlight = Color(0xFFE8C93A), highlightAlpha = 0.55f,
    stampPass = Color(0xFF4CC27A), stampFail = Color(0xFFFF6B5E), stampReview = Color(0xFFF0A23A),
    srcDevice = Color(0xFF34D399), srcCloud = Color(0xFF7AA2FF), srcNoLocal = Color(0xFFA3B1C6), srcQueued = Color(0xFFF0A23A),
)

val LocalNk = staticCompositionLocalOf { NkDark }

/** True when the system animator duration scale is 0 (reduce motion). */
val LocalReduceMotion = compositionLocalOf { false }

object Nk {
    val palette: NkPalette @Composable @ReadOnlyComposable get() = LocalNk.current
}

val Kalam = FontFamily(
    Font(R.font.kalam_regular, FontWeight.Normal),
    Font(R.font.kalam_regular, FontWeight.Medium),
    Font(R.font.kalam_bold, FontWeight.SemiBold),
    Font(R.font.kalam_bold, FontWeight.Bold),
    Font(R.font.kalam_bold, FontWeight.Black),
)

private fun kalam(size: Int, line: Int, w: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = Kalam, fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)

private fun sans(size: Int, line: Int, w: FontWeight = FontWeight.Normal) =
    TextStyle(fontWeight = w, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp, fontFeatureSettings = "tnum")

/** Kalam for display/headline/title/label; default sans with tabular numbers for body and data. */
private fun notebookTypography() = Typography(
    displayLarge = kalam(52, 62), displayMedium = kalam(44, 54), displaySmall = kalam(36, 46),
    headlineLarge = kalam(32, 42), headlineMedium = kalam(28, 38), headlineSmall = kalam(24, 34),
    titleLarge = kalam(22, 32), titleMedium = kalam(18, 28), titleSmall = kalam(16, 26),
    labelLarge = kalam(16, 24), labelMedium = kalam(14, 22, FontWeight.Normal), labelSmall = kalam(12, 18, FontWeight.Normal),
    bodyLarge = sans(16, 24), bodyMedium = sans(14, 20), bodySmall = sans(12, 17),
)

private fun scheme(p: NkPalette) = if (p.dark) darkColorScheme(
    primary = p.ink, onPrimary = p.paper, primaryContainer = p.marker2, onPrimaryContainer = p.ink,
    secondary = p.inkSoft, onSecondary = p.paper,
    background = p.paper, onBackground = p.ink, surface = p.paper, onSurface = p.ink,
    surfaceVariant = p.marker1, onSurfaceVariant = p.inkSoft,
    surfaceContainer = p.paperRaised, surfaceContainerHigh = p.paperRaised, surfaceContainerHighest = p.marker1,
    outline = p.inkSoft, outlineVariant = p.marker3, error = p.stampFail, onError = p.paper,
) else lightColorScheme(
    primary = p.ink, onPrimary = p.paper, primaryContainer = p.marker2, onPrimaryContainer = p.ink,
    secondary = p.inkSoft, onSecondary = p.paper,
    background = p.paper, onBackground = p.ink, surface = p.paper, onSurface = p.ink,
    surfaceVariant = p.marker1, onSurfaceVariant = p.inkSoft,
    surfaceContainer = p.paperRaised, surfaceContainerHigh = p.paperRaised, surfaceContainerHighest = p.marker1,
    outline = p.inkSoft, outlineVariant = p.marker3, error = p.stampFail, onError = p.paper,
)

/** Dark ("night shift") is the default; light ("paper") is a user choice from About. */
@Composable
fun NirikshakTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val palette = if (dark) NkDark else NkLight
    val ctx = LocalContext.current
    val reduce = remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    CompositionLocalProvider(LocalNk provides palette, LocalReduceMotion provides reduce) {
        MaterialTheme(
            colorScheme = scheme(palette), typography = notebookTypography(),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
            ),
            content = content,
        )
    }
}
