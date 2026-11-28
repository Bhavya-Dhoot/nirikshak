package app.nirikshak.ui.doodle

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.nirikshak.ui.theme.LocalReduceMotion
import app.nirikshak.ui.theme.Nk
import kotlin.random.Random

// ---------------------------------------------------------------- Tag (inference chip shape)

/**
 * Hand-outlined luggage tag: chamfered left end with a punched hole, outlined in [color], text and icon in the
 * same colour on paper-raised. Callers pass the text and colour computed by the chip logic.
 */
@Composable
fun LuggageTag(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    seed: Int = text.hashCode(),
    maxLines: Int = 1,
) {
    val nk = Nk.palette
    Row(
        modifier.drawWithCache {
            val rnd = Random(seed)
            fun n(a: Float = 0.9.dp.toPx()) = (rnd.nextFloat() * 2f - 1f) * a
            val inset = 2.dp.toPx()
            val w = size.width - 2 * inset; val h = size.height - 2 * inset
            val c = (h * 0.42f).coerceAtMost(w / 3f)
            val path = Path().apply {
                moveTo(c + n(), n())
                quadraticTo(w / 2, n(), w + n(), n())
                quadraticTo(w + n(), h / 2, w + n(), h + n())
                quadraticTo(w / 2, h + n(), c + n(), h + n())
                quadraticTo(c / 2, h - c / 3 + n(), n(), h / 2 + n())
                quadraticTo(c / 2, c / 3 + n(), c + n() + 2f, n() - 1f)
            }
            val sw = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val hole = Offset(c * 0.95f, h / 2f)
            onDrawBehind {
                translate(inset, inset) {
                    drawPath(path, nk.paperRaised, style = Fill)
                    drawPath(path, color, style = sw)
                    drawCircle(color, 2.dp.toPx(), hole, style = Stroke(1.4.dp.toPx()))
                }
            }
        }.padding(start = 20.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(16.dp), tint = color)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text, color = color, style = MaterialTheme.typography.labelMedium, maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** Small hand-outlined label (severity, hold, released). Text and colour are supplied by the caller. */
@Composable
fun MiniTag(text: String, color: Color, modifier: Modifier = Modifier, seed: Int = text.hashCode()) {
    val nk = Nk.palette
    Text(
        text, color = color, style = MaterialTheme.typography.labelMedium,
        modifier = modifier.wobblyBorder(seed, color, 1.5.dp, nk.paperRaised, radius = 6.dp).padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

// ---------------------------------------------------------------- Sticky note

val NoteFill = Color(0xFFFFF3B0)
val NoteInk = Color(0xFF2A2417)

/** Pale yellow note, slight rotation, tape strip on top. Text inside uses a fixed dark ink in both themes. */
@Composable
fun StickyNote(
    modifier: Modifier = Modifier,
    rotation: Float = -1f,
    seed: Int = 9,
    content: @Composable ColumnScope.() -> Unit,
) {
    val nk = Nk.palette
    Box(modifier.padding(top = 10.dp, end = 4.dp, bottom = 4.dp)) {
        Column(
            Modifier
                .graphicsLayer { rotationZ = rotation }
                .markerShadow(seed, 3.dp, 4.dp)
                .drawWithCache {
                    val path = wobblyRectPath(size.width, size.height, seed, 4.dp.toPx(), 0.8.dp.toPx(), 0f)
                    val tapeW = 54.dp.toPx(); val tapeH = 15.dp.toPx()
                    onDrawBehind {
                        drawPath(path, NoteFill, style = Fill)
                        drawPath(path, Color(0x33000000), style = Stroke(1.dp.toPx()))
                        rotate(-3f, Offset(size.width / 2, 0f)) {
                            drawRect(
                                nk.marker3.copy(alpha = 0.55f), Offset(size.width / 2 - tapeW / 2, -tapeH / 2 - 2.dp.toPx()),
                                androidx.compose.ui.geometry.Size(tapeW, tapeH),
                            )
                        }
                    }
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides NoteInk) { content() }
        }
    }
}

// ---------------------------------------------------------------- Pencil progress

/** Progress as a pencil line drawn across a track. [progress] null means indeterminate. */
@Composable
fun PencilProgress(modifier: Modifier = Modifier, progress: Float? = null, seed: Int = 4) {
    val nk = Nk.palette
    val reduce = LocalReduceMotion.current
    val phase by rememberInfiniteTransition(label = "pencil").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    )
    Box(
        modifier.fillMaxWidth().height(16.dp).drawWithCache {
            val w = size.width; val y = size.height / 2f
            val track = waveLinePath(0f, w, y, seed, 1.2.dp.toPx(), 18.dp.toPx())
            val line = waveLinePath(0f, w, y, seed + 5, 1.6.dp.toPx(), 14.dp.toPx())
            val tm = androidx.compose.ui.graphics.PathMeasure().apply { setPath(line, false) }
            val seg = Path()
            val ts = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            val ls = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                drawPath(track, nk.marker2, style = ts)
                val (a, b) = when {
                    progress != null -> 0f to progress.coerceIn(0f, 1f)
                    reduce -> 0f to 0.4f
                    else -> {
                        val head = phase * 1.4f
                        (head - 0.4f).coerceIn(0f, 1f) to head.coerceIn(0f, 1f)
                    }
                }
                if (b > a) {
                    seg.reset(); tm.getSegment(tm.length * a, tm.length * b, seg, true)
                    drawPath(seg, nk.ink, style = ls)
                    val tip = Offset(w * b, y)
                    val tp = Path().apply { moveTo(tip.x + 9.dp.toPx(), y); lineTo(tip.x + 1.dp.toPx(), y - 4.dp.toPx()); lineTo(tip.x + 1.dp.toPx(), y + 4.dp.toPx()); close() }
                    drawPath(tp, nk.highlight)
                    drawPath(tp, nk.ink, style = Stroke(1.2.dp.toPx(), join = StrokeJoin.Round))
                }
            }
        },
    )
}

/** Slowly turning hourglass for waiting states; static under reduced motion. */
@Composable
fun HourglassSpinner(modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val nk = Nk.palette
    val reduce = LocalReduceMotion.current
    val turn by rememberInfiniteTransition(label = "hg").animateFloat(
        0f, 180f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "turn",
    )
    Icon(DoodleIcons.Hourglass, null, modifier.size(size).graphicsLayer { rotationZ = if (reduce) 0f else turn }, tint = nk.ink)
}

// ---------------------------------------------------------------- Notebook cover

/** Notebook cover: raised page with a marker shadow, ruled outline and binding rings down the left edge. */
@Composable
fun NotebookCover(modifier: Modifier = Modifier, seed: Int = 17, content: @Composable BoxScope.() -> Unit) {
    val nk = Nk.palette
    Box(modifier.padding(end = 6.dp, bottom = 6.dp)) {
        Box(
            Modifier.fillMaxWidth()
                .markerShadow(seed, 5.dp, 14.dp)
                .wobblyBorder(seed, nk.ink, 2.4.dp, nk.paperRaised, radius = 14.dp)
                .drawBehind {
                    val gap = 34.dp.toPx()
                    var y = 30.dp.toPx()
                    while (y < size.height - 20.dp.toPx()) {
                        drawOval(nk.paper, Offset(5.dp.toPx(), y - 5.dp.toPx()), androidx.compose.ui.geometry.Size(16.dp.toPx(), 10.dp.toPx()))
                        drawOval(
                            nk.ink, Offset(5.dp.toPx(), y - 5.dp.toPx()), androidx.compose.ui.geometry.Size(16.dp.toPx(), 10.dp.toPx()),
                            style = Stroke(1.6.dp.toPx()),
                        )
                        y += gap
                    }
                    translate(34.dp.toPx(), 0f) { drawLine(nk.stampFail.copy(alpha = 0.55f), Offset(0f, 10.dp.toPx()), Offset(0f, size.height - 10.dp.toPx()), 1.4.dp.toPx()) }
                }
                .padding(start = 44.dp, end = 18.dp, top = 22.dp, bottom = 22.dp),
            content = content,
        )
    }
}
