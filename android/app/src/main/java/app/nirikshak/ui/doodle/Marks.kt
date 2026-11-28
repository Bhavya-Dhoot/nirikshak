package app.nirikshak.ui.doodle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nirikshak.ui.theme.Kalam
import app.nirikshak.ui.theme.LocalReduceMotion
import app.nirikshak.ui.theme.Nk
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch
import kotlin.random.Random

// ---------------------------------------------------------------- Banner

/** Ribbon banner behind a page title: fineliner outline, folded ends, marker-1 fill. */
@Composable
fun Banner(text: String, modifier: Modifier = Modifier, seed: Int = text.hashCode()) {
    val nk = Nk.palette
    Box(
        modifier.drawWithCache {
            val rnd = Random(seed)
            fun n(a: Float = 1.2.dp.toPx()) = (rnd.nextFloat() * 2f - 1f) * a
            val w = size.width; val h = size.height
            val tail = 26.dp.toPx(); val drop = 7.dp.toPx(); val fold = 14.dp.toPx()
            val body = Path().apply {
                moveTo(fold + n(), n()); quadraticTo(w / 2, n(2.dp.toPx()), w - fold + n(), n())
                lineTo(w - fold + n(), h - drop + n()); quadraticTo(w / 2, h - drop + n(2.dp.toPx()), fold + n(), h - drop + n()); close()
            }
            val left = Path().apply {
                moveTo(n(), drop + n()); lineTo(tail + n(), drop + n()); lineTo(tail, h - drop + 2f); lineTo(n(), h + n())
                lineTo(tail * 0.4f, (h + drop) / 2f); close()
            }
            val right = Path().apply {
                moveTo(w + n(), drop + n()); lineTo(w - tail + n(), drop + n()); lineTo(w - tail, h - drop + 2f); lineTo(w + n(), h + n())
                lineTo(w - tail * 0.4f, (h + drop) / 2f); close()
            }
            val sw = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                drawPath(left, nk.marker2); drawPath(left, nk.ink, style = sw)
                drawPath(right, nk.marker2); drawPath(right, nk.ink, style = sw)
                drawPath(body, nk.marker1); drawPath(body, nk.ink, style = sw)
            }
        }.padding(horizontal = 32.dp, vertical = 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.headlineSmall, color = nk.ink)
    }
}

// ---------------------------------------------------------------- Fat arrow

/** Hand-drawn fat arrow for flows (device -> cloud). */
@Composable
fun FatArrow(modifier: Modifier = Modifier, seed: Int = 3, vertical: Boolean = false) {
    val nk = Nk.palette
    Box(
        modifier.size(width = 64.dp, height = 34.dp).drawWithCache {
            val rnd = Random(seed)
            fun n(a: Float = 1.dp.toPx()) = (rnd.nextFloat() * 2f - 1f) * a
            val w = size.width; val h = size.height
            val p = Path().apply {
                moveTo(2f + n(), h * 0.30f + n()); lineTo(w * 0.58f + n(), h * 0.27f + n()); lineTo(w * 0.55f + n(), 2f + n())
                lineTo(w - 2f, h * 0.5f + n()); lineTo(w * 0.56f + n(), h - 2f + n()); lineTo(w * 0.58f + n(), h * 0.73f + n())
                lineTo(2f + n(), h * 0.70f + n()); close()
            }
            val sw = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                if (vertical) rotate(90f) { drawPath(p, nk.marker2); drawPath(p, nk.ink, style = sw) }
                else { drawPath(p, nk.marker2); drawPath(p, nk.ink, style = sw) }
            }
        },
    )
}

// ---------------------------------------------------------------- Number circle

/** Step number or count in a hand-drawn circle that overshoots past closure. */
@Composable
fun NumberCircle(n: Int, modifier: Modifier = Modifier, size: Dp = 34.dp, seed: Int = n * 7 + 1) {
    val nk = Nk.palette
    Box(
        modifier.size(size).drawWithCache {
            val rnd = Random(seed)
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f - 3.dp.toPx()
            val p = Path()
            val steps = 40
            val start = -1.9f
            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val a = start + t * 2f * PI.toFloat() * 1.12f
                val rr = r * (0.94f + 0.1f * t) + (rnd.nextFloat() - 0.5f) * 1.2.dp.toPx()
                val x = c.x + cos(a) * rr; val y = c.y + sin(a) * rr
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            val sw = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                drawCircle(nk.paperRaised, r * 0.96f, c)
                drawPath(p, nk.ink, style = sw)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Text("$n", style = MaterialTheme.typography.titleSmall, color = nk.ink, fontSize = (size.value * 0.46f).sp, lineHeight = (size.value * 0.6f).sp)
    }
}

