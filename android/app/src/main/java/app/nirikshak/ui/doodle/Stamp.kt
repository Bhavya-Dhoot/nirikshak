package app.nirikshak.ui.doodle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nirikshak.ui.theme.Kalam
import app.nirikshak.ui.theme.LocalReduceMotion
import app.nirikshak.ui.theme.Nk
import kotlin.random.Random
import kotlinx.coroutines.launch

enum class StampSize { Big, Small }

/**
 * QC rubber stamp: double border, rotated, uneven ink, icon + English + Hindi. Meaning never rests on colour
 * alone. [arrive] plays the draw-on (350 ms) and the thunk (scale 1.12 -> 1, rotation settles, 180 ms); it is a
 * no-op when the system animator scale is 0. Big stamps ink the words in the stamp colour (large text); small
 * ones keep the words in `ink` so small text stays AA on paper.
 */
@Composable
fun Stamp(
    english: String,
    hindi: String,
    color: Color,
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: StampSize = StampSize.Big,
    arrive: Boolean = false,
    seed: Int = english.hashCode(),
) {
    val nk = Nk.palette
    val big = size == StampSize.Big
    val rest = if (big) -4f else -3f
    val animate = arrive && !LocalReduceMotion.current
    val draw = remember { Animatable(if (animate) 0f else 1f) }
    val scale = remember { Animatable(if (animate) 1.12f else 1f) }
    val rot = remember { Animatable(if (animate) -9f else rest) }
    LaunchedEffect(Unit) {
        if (animate) {
            launch { draw.animateTo(1f, tween(350, easing = LinearEasing)) }
            launch { scale.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
            launch { rot.animateTo(rest, tween(180, easing = FastOutSlowInEasing)) }
        }
    }
    val wordColor = if (big) color else nk.ink
    Box(
        modifier
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value; rotationZ = rot.value }
            .clearAndSetSemantics { contentDescription = description }
            .drawWithCache {
                val outerInset = (if (big) 3.dp else 1.5.dp).toPx()
                val innerInset = (if (big) 9.dp else 5.dp).toPx()
                val outer = wobblyRectPath(
                    this.size.width - 2 * outerInset, this.size.height - 2 * outerInset, seed,
                    (if (big) 10.dp else 6.dp).toPx(), (if (big) 1.1.dp else 0.6.dp).toPx(), (if (big) 4.dp else 2.dp).toPx(),
                )
                val inner = wobblyRectPath(
                    this.size.width - 2 * innerInset, this.size.height - 2 * innerInset, seed + 1,
                    (if (big) 6.dp else 3.dp).toPx(), (if (big) 0.8.dp else 0.4.dp).toPx(), (if (big) 3.dp else 1.5.dp).toPx(),
                )
                val outerM = PathMeasure().apply { setPath(outer, false) }
                val innerM = PathMeasure().apply { setPath(inner, false) }
                val seg = Path()
                val swOuter = Stroke((if (big) 3.8.dp else 2.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val swInner = Stroke((if (big) 1.8.dp else 1.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val w = this.size.width; val h = this.size.height
                val rnd = Random(seed * 31 + 7)
                val specks = List(if (big) 30 else 6) {
                    Triple(Offset(rnd.nextFloat() * w, rnd.nextFloat() * h), (0.5f + rnd.nextFloat() * 0.9f).dp.toPx(), 0)
                }
                onDrawWithContent {
                    val p = draw.value
                    translate(outerInset, outerInset) {
                        drawPath(outer, nk.paperRaised, style = Fill)
                        drawPath(outer, color.copy(alpha = 0.10f), style = Fill)
                        if (p >= 1f) drawPath(outer, color, style = swOuter)
                        else { seg.reset(); outerM.getSegment(0f, outerM.length * p, seg, true); drawPath(seg, color, style = swOuter) }
                    }
                    translate(innerInset, innerInset) {
                        if (p >= 1f) drawPath(inner, color, style = swInner)
                        else { seg.reset(); innerM.getSegment(0f, innerM.length * p, seg, true); drawPath(seg, color, style = swInner) }
                    }
                    drawContent()
                    specks.forEach { (o, r, _) -> drawCircle(nk.paperRaised, r, o) }
                }
            }
            .padding(horizontal = if (big) 24.dp else 10.dp, vertical = if (big) 14.dp else 3.dp),
    ) {
        Row(
            Modifier.graphicsLayer { alpha = draw.value.coerceIn(0f, 1f) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(if (big) 54.dp else 18.dp), tint = color)
            Spacer(Modifier.width(if (big) 12.dp else 5.dp))
            if (big) {
                Column {
                    Text(english, color = wordColor, fontFamily = Kalam, fontWeight = FontWeight.Bold, fontSize = 48.sp, lineHeight = 54.sp)
                    Text(hindi, color = wordColor, fontFamily = Kalam, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 34.sp)
                }
            } else {
                Text(english, color = wordColor, fontFamily = Kalam, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.width(5.dp))
                Text(hindi, color = wordColor, fontFamily = Kalam, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 20.sp)
            }
        }
    }
}
