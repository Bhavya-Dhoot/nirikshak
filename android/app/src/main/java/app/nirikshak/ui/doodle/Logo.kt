package app.nirikshak.ui.doodle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import app.nirikshak.ui.theme.Kalam
import app.nirikshak.ui.theme.LocalReduceMotion
import app.nirikshak.ui.theme.Nk

/**
 * Logo geometry on a 108 grid (same numbers as res/drawable/ic_launcher_foreground.xml): a magnifying glass drawn
 * as one fineliner loop with a tick inside the lens and a pencil handle, over the corner of a small pack outline,
 * with a highlighter swipe behind the tick.
 */
object LogoPaths {
    const val PACK = "M47 51 L46.4 84 L83.6 83.4 L83 50.6 M44.6 50.2 L85 51.4"
    const val LENS = "M46 27.6 C56.5 27.2 64.6 35.5 64.2 46 C63.8 56.4 55 64.4 45 64 C34.8 63.6 27.6 55 28 45 C28.4 35 36 27.8 46.2 28.2 L49.4 29.4"
    const val TICK = "M37 46 L43.5 53 L56 38.5"
    const val HANDLE = "M58.8 59 L77.4 77.6 M74.4 80.6 L80.4 74.6"
    const val SWIPE = "M34 45.4 L58.4 34.6 L61 42.6 L38 55.8 Z"
}

@Composable
fun NirikshakLogo(
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    drawOn: Boolean = false,
    wordmark: Boolean = false,
) {
    val nk = Nk.palette
    val animate = drawOn && !LocalReduceMotion.current
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (animate) progress.animateTo(1f, tween(900, easing = LinearEasing)) }
    val strokes = remember { listOf(LogoPaths.PACK, LogoPaths.LENS, LogoPaths.TICK, LogoPaths.HANDLE).map { PathParser().parsePathString(it).toPath() } }
    val swipe = remember { PathParser().parsePathString(LogoPaths.SWIPE).toPath() }
    Column(modifier.clearAndSetSemantics { contentDescription = "Nirikshak logo" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(size)) {
            val s = this.size.minDimension / 108f
            val p = progress.value
            scale(s, s, pivot = Offset.Zero) {
                // swipe first so the tick sits on it
                drawPath(swipe, nk.highlight.copy(alpha = nk.highlightAlpha * ((p - 0.55f) / 0.25f).coerceIn(0f, 1f)), style = Fill)
                val sw = Stroke(3.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val n = strokes.size
                val seg = Path()
                strokes.forEachIndexed { i, path ->
                    val t = (p * n - i).coerceIn(0f, 1f)
                    if (t >= 1f) drawPath(path, nk.ink, style = sw)
                    else if (t > 0f) {
                        val pm = PathMeasure().apply { setPath(path, false) }
                        seg.reset(); pm.getSegment(0f, pm.length * t, seg, true)
                        drawPath(seg, nk.ink, style = sw)
                    }
                }
            }
        }
        if (wordmark) {
            Text("Nirikshak", fontFamily = Kalam, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 46.sp, color = nk.ink)
            Text("निरीक्षक", fontFamily = Kalam, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 30.sp, color = nk.inkSoft)
        }
    }
}
