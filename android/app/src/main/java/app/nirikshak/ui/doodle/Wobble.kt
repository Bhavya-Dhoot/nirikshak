package app.nirikshak.ui.doodle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.composed
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nirikshak.ui.theme.Nk
import kotlin.math.min
import kotlin.random.Random

/**
 * Hand-drawn rounded rectangle. Seeded, so the same seed always gives the same wobble (nothing "boils" on
 * recomposition). The stroke starts a little inside the top edge and ends past where it began, like a fineliner.
 */
fun wobblyRectPath(w: Float, h: Float, seed: Int, radius: Float, jitter: Float, overshoot: Float): Path {
    val rnd = Random(seed)
    fun n(a: Float = jitter) = (rnd.nextFloat() * 2f - 1f) * a
    val r = min(radius, min(w, h) / 2.2f).coerceAtLeast(1f)
    val p = Path()
    p.moveTo(r + n(), n())
    // edge helper: bow the middle of a straight edge by a perpendicular offset
    fun edge(x1: Float, y1: Float, x2: Float, y2: Float) {
        val mx = (x1 + x2) / 2f; val my = (y1 + y2) / 2f
        p.quadraticTo(mx + n(), my + n(), x2 + n(), y2 + n())
    }
    edge(r, 0f, w - r, 0f)
    p.quadraticTo(w + n(), n(), w + n(), r + n())
    edge(w, r, w, h - r)
    p.quadraticTo(w + n(), h + n(), w - r + n(), h + n())
    edge(w - r, h, r, h)
    p.quadraticTo(n(), h + n(), n(), h - r + n())
    edge(0f, h - r, 0f, r)
    p.quadraticTo(n(), n(), r + n(), n())
    // overshoot: carry on past the start point
    p.quadraticTo(r + overshoot / 2f, n(), r + overshoot, n())
    return p
}

/** Path for a ragged line from x0 to x1 at height y (used for rules, underlines, tracks). */
fun waveLinePath(x0: Float, x1: Float, y: Float, seed: Int, amp: Float, step: Float): Path {
    val rnd = Random(seed)
    val p = Path()
    p.moveTo(x0, y + (rnd.nextFloat() * 2f - 1f) * amp)
    var x = x0
    while (x < x1) {
        val nx = min(x + step, x1)
        p.quadraticTo((x + nx) / 2f, y + (rnd.nextFloat() * 2f - 1f) * amp, nx, y + (rnd.nextFloat() * 2f - 1f) * amp)
        x = nx
    }
    return p
}

/**
 * Hand-drawn box: optional fill, then the fineliner outline. The path is cached per size and seed.
 * Pass a seed derived from stable content (an id), not a random value.
 */
fun Modifier.wobblyBorder(
    seed: Int,
    color: Color,
    strokeWidth: Dp = 2.dp,
    fill: Color = Color.Unspecified,
    radius: Dp = 12.dp,
): Modifier = drawWithCache {
    val inset = strokeWidth.toPx() * 1.2f + 1.dp.toPx()
    val w = (size.width - 2 * inset).coerceAtLeast(1f)
    val h = (size.height - 2 * inset).coerceAtLeast(1f)
    val path = wobblyRectPath(w, h, seed, radius.toPx(), 1.5.dp.toPx(), 4.dp.toPx())
    val stroke = Stroke(strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    onDrawBehind {
        translate(inset, inset) {
            if (fill != Color.Unspecified) drawPath(path, fill, style = Fill)
            drawPath(path, color, style = stroke)
        }
    }
}

/**
 * Grey marker block offset down-right with a ragged edge, instead of a drop shadow. Draws outside the bounds,
 * so leave 6 dp to the right and below inside any clipping parent.
 */
fun Modifier.markerShadow(seed: Int = 11, offset: Dp = 4.dp, radius: Dp = 12.dp): Modifier = composed {
    val color = Nk.palette.marker2
    drawWithCache {
        val inset = 3.dp.toPx()
        val path = wobblyRectPath(
            (size.width - 2 * inset).coerceAtLeast(1f), (size.height - 2 * inset).coerceAtLeast(1f),
            seed, radius.toPx(), 2.dp.toPx(), 0f,
        )
        val o = offset.toPx()
        onDrawBehind { translate(inset + o, inset + o) { drawPath(path, color, style = Fill) } }
    }
}

/** Dots on a 20 dp pitch. Page background only; tables and cards sit on paper-raised and hide it. */
fun Modifier.dotGrid(color: Color, pitch: Dp = 20.dp): Modifier = drawWithCache {
    val step = pitch.toPx()
    val pts = ArrayList<Offset>()
    var y = step / 2f
    while (y < size.height) {
        var x = step / 2f
        while (x < size.width) { pts.add(Offset(x, y)); x += step }
        y += step
    }
    val dia = 1.8.dp.toPx()
    onDrawBehind { drawPoints(pts, PointMode.Points, color, strokeWidth = dia, cap = StrokeCap.Round) }
}

@Composable
fun DotGridBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val nk = Nk.palette
    Box(modifier.fillMaxSize().background(nk.paper).dotGrid(nk.dot), content = content)
}

/** A slightly tilted yellow swipe behind the one thing that matters. Use behind large or bold text only. */
fun Modifier.highlighter(seed: Int = 5): Modifier = composed {
    val nk = Nk.palette
    val color = nk.highlight.copy(alpha = nk.highlightAlpha)
    drawBehind {
        val rnd = Random(seed)
        fun n(a: Float) = (rnd.nextFloat() * 2f - 1f) * a
        val w = size.width; val h = size.height
        val ex = 5.dp.toPx(); val j = 1.5.dp.toPx()
        val p = Path().apply {
            moveTo(-ex, h * 0.34f + n(j))
            quadraticTo(w * 0.5f, h * 0.22f + n(j), w + ex, h * 0.28f + n(j))
            lineTo(w + ex - 2.dp.toPx(), h * 0.62f + n(j))
            lineTo(w + ex, h * 0.94f + n(j))
            quadraticTo(w * 0.5f, h * 0.9f + n(j), -ex, h * 0.98f + n(j))
            lineTo(-ex + 2.dp.toPx(), h * 0.62f + n(j))
            close()
        }
        drawPath(p, color, style = Fill)
    }
}

/** Hand-drawn circle: one loop that overshoots past closure, seeded like [wobblyBorder]. */
fun Modifier.wobblyCircle(seed: Int, color: Color, strokeWidth: Dp = 2.dp, fill: Color = Color.Unspecified): Modifier = drawWithCache {
    val rnd = Random(seed)
    val c = Offset(size.width / 2f, size.height / 2f)
    val r = size.minDimension / 2f - strokeWidth.toPx() - 1.dp.toPx()
    val p = Path()
    val steps = 48
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val a = -1.9f + t * 2f * Math.PI.toFloat() * 1.1f
        val rr = r * (0.97f + 0.05f * t) + (rnd.nextFloat() - 0.5f) * 1.4.dp.toPx()
        val x = c.x + kotlin.math.cos(a) * rr; val y = c.y + kotlin.math.sin(a) * rr
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    val sw = Stroke(strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    onDrawBehind {
        if (fill != Color.Unspecified) drawCircle(fill, r, c)
        drawPath(p, color, style = sw)
    }
}
