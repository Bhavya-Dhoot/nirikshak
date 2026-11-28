package app.nirikshak.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.nirikshak.R
import app.nirikshak.data.ModelState
import app.nirikshak.domain.CheckSeverity
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Verdict
import app.nirikshak.ui.doodle.DoodleIcons
import app.nirikshak.ui.doodle.HourglassSpinner
import app.nirikshak.ui.doodle.LuggageTag
import app.nirikshak.ui.doodle.MiniTag
import app.nirikshak.ui.doodle.NirikshakLogo
import app.nirikshak.ui.doodle.NoteInk
import app.nirikshak.ui.doodle.NumberCircle
import app.nirikshak.ui.doodle.PencilProgress
import app.nirikshak.ui.doodle.Stamp
import app.nirikshak.ui.doodle.StampSize
import app.nirikshak.ui.doodle.StickyNote
import app.nirikshak.ui.doodle.markerShadow
import app.nirikshak.ui.doodle.waveLinePath
import app.nirikshak.ui.doodle.wobblyBorder
import app.nirikshak.ui.theme.Nk

// ---------------------------------------------------------------- inference chip

@Composable
fun SourceChip(
    source: InferenceSource,
    model: String,
    modelState: ModelState,
    modifier: Modifier = Modifier,
    hasQueuedJob: Boolean = false,
) {
    val spec = sourceChipSpec(source, model, modelState, hasQueuedJob)
    val icon = when (source) {
        InferenceSource.ON_DEVICE -> DoodleIcons.Phone
        InferenceSource.IN_CLOUD -> if (localModelPresent(modelState)) DoodleIcons.Cloud else DoodleIcons.CloudOff
        InferenceSource.NONE -> if (hasQueuedJob) DoodleIcons.Hourglass else DoodleIcons.CloudOff
    }
    LuggageTag(
        spec.text, Nk.palette.chip(spec.color), modifier.semantics { contentDescription = "Inference source: ${spec.text}" }, icon,
    )
}

// ---------------------------------------------------------------- verdicts

@Composable
fun verdictColor(v: Verdict): Color = when (v) {
    Verdict.PASS -> Nk.palette.stampPass
    Verdict.FAIL -> Nk.palette.stampFail
    Verdict.NEEDS_REVIEW -> Nk.palette.stampReview
}

fun verdictIcon(v: Verdict): ImageVector = when (v) {
    Verdict.PASS -> DoodleIcons.Check
    Verdict.FAIL -> DoodleIcons.Cross
    Verdict.NEEDS_REVIEW -> DoodleIcons.Eye
}

@Composable
fun verdictWord(v: Verdict): String = verdictEnglish(v) + " / " + verdictHindi(v)

@Composable
fun verdictEnglish(v: Verdict): String = when (v) {
    Verdict.PASS -> stringResource(R.string.verdict_pass_en)
    Verdict.FAIL -> stringResource(R.string.verdict_fail_en)
    Verdict.NEEDS_REVIEW -> stringResource(R.string.verdict_review_en)
}

@Composable
fun verdictHindi(v: Verdict): String = when (v) {
    Verdict.PASS -> stringResource(R.string.verdict_pass_hi)
    Verdict.FAIL -> stringResource(R.string.verdict_fail_hi)
    Verdict.NEEDS_REVIEW -> stringResource(R.string.verdict_review_hi)
}

/** Small rubber stamp for rows and pills: colour + icon + word. */
@Composable
fun VerdictBadge(verdict: Verdict, modifier: Modifier = Modifier, seed: Int = verdict.ordinal + 5) {
    Stamp(
        verdictEnglish(verdict), verdictHindi(verdict), verdictColor(verdict), verdictIcon(verdict),
        "Verdict ${verdictWord(verdict)}", modifier, StampSize.Small, seed = seed,
    )
}

/** Big stamp, readable from across a line. [arrive] plays the draw-on and thunk (live result only). */
@Composable
fun VerdictHeader(verdict: Verdict, modifier: Modifier = Modifier, subtitle: @Composable (() -> Unit)? = null, arrive: Boolean = false) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Stamp(
            verdictEnglish(verdict), verdictHindi(verdict), verdictColor(verdict), verdictIcon(verdict),
            "Verdict ${verdictEnglish(verdict)}, ${verdictHindi(verdict)}", Modifier.padding(10.dp), StampSize.Big,
            arrive = arrive, seed = verdict.ordinal * 13 + 2,
        )
        if (subtitle != null) { Spacer(Modifier.height(6.dp)); subtitle() }
    }
}

@Composable
fun severityColor(sev: String): Color {
    val nk = Nk.palette
    return when (sev) {
        "CRITICAL" -> nk.stampFail
        "MAJOR" -> if (nk.dark) Color(0xFFFB923C) else Color(0xFFC2410C)
        "REVIEW" -> nk.stampReview
        else -> nk.inkSoft
    }
}

@Composable
fun SeverityTag(severity: Severity?, modifier: Modifier = Modifier) {
    if (severity == null || severity == Severity.NONE) return
    Tag(severity.name, severityColor(severity.name), modifier)
}

@Composable
fun SeverityTag(severity: CheckSeverity?, modifier: Modifier = Modifier) {
    if (severity == null) return
    Tag(severity.name, severityColor(severity.name), modifier)
}

/** Small hand-outlined label. Text and colour come from the caller. */
@Composable
fun Tag(text: String, color: Color, modifier: Modifier = Modifier) = MiniTag(text, color, modifier)

// ---------------------------------------------------------------- offline, header

/** Offline is a normal state: a sticky note with the queue count. */
@Composable
fun OfflineBanner(pendingJobs: Int, modifier: Modifier = Modifier) {
    StickyNote(modifier.fillMaxWidth().padding(horizontal = 12.dp).semantics { contentDescription = "Offline banner" }, rotation = -0.8f) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(DoodleIcons.CloudOff, null, Modifier.size(24.dp), tint = NoteInk)
            Spacer(Modifier.width(10.dp))
            Text(
                pluralStringResource(R.plurals.offline_banner, pendingJobs, pendingJobs),
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Global top header: online state, pending cloud jobs, Sync now. */
@Composable
fun GlobalHeader(
    online: Boolean, pendingJobs: Int, draining: Boolean, onSync: () -> Unit, modifier: Modifier = Modifier,
) {
    val nk = Nk.palette
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp).drawBehind {
            drawPath(
                waveLinePath(8.dp.toPx(), size.width - 8.dp.toPx(), size.height - 1.dp.toPx(), 5, 1.dp.toPx(), 30.dp.toPx()),
                nk.marker3, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
            )
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NirikshakLogo(size = 30.dp)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(10.dp))
        Icon(
            if (online) DoodleIcons.Cloud else DoodleIcons.CloudOff, null, Modifier.size(20.dp),
            tint = if (online) nk.stampPass else nk.srcQueued,
        )
        Spacer(Modifier.width(3.dp))
        Text(if (online) "Online" else "Offline", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.clearAndSetSemantics { contentDescription = "$pendingJobs cloud jobs pending" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NumberCircle(pendingJobs, size = 30.dp, seed = 41)
            Spacer(Modifier.width(3.dp))
            Text(
                "pending", style = MaterialTheme.typography.labelSmall,
                color = if (pendingJobs > 0) nk.ink else nk.inkSoft,
            )
        }
        val syncDesc = stringResource(R.string.action_sync_now)
        val canSync = online && !draining
        Box(
            Modifier.size(48.dp)
                .clickable(enabled = canSync, role = Role.Button, onClick = onSync)
                .semantics { contentDescription = syncDesc },
            contentAlignment = Alignment.Center,
        ) {
            if (draining) HourglassSpinner(size = 24.dp)
            else Icon(DoodleIcons.Sync, null, Modifier.size(26.dp), tint = if (canSync) nk.ink else nk.marker3)
        }
    }
}

// ---------------------------------------------------------------- states

@Composable
fun LoadingView(label: String = "Loading", modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HourglassSpinner(size = 56.dp)
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = Nk.palette.inkSoft)
        Spacer(Modifier.height(14.dp))
        PencilProgress(Modifier.width(200.dp))
    }
}

@Composable
fun EmptyView(
    title: String, body: String, modifier: Modifier = Modifier, icon: ImageVector = DoodleIcons.Warning,
    actionLabel: String? = null, onAction: (() -> Unit)? = null,
) {
    val nk = Nk.palette
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(64.dp), tint = nk.ink)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = nk.inkSoft)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            BigButton(actionLabel, onAction, Modifier.width(240.dp))
        }
    }
}

@Composable
fun ErrorView(message: String, onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    EmptyView(
        title = "Something went wrong", body = message, modifier = modifier,
        actionLabel = if (onRetry != null) "Try again" else null, onAction = onRetry,
    )
}

// ---------------------------------------------------------------- boxes and buttons

/** Raised notebook box with a marker shadow and a hand-drawn outline. */
@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val nk = Nk.palette
    val seed = title.hashCode()
    Box(modifier.fillMaxWidth().padding(end = 6.dp, bottom = 6.dp)) {
        Column(
            Modifier.fillMaxWidth().markerShadow(seed).wobblyBorder(seed, nk.ink, 1.8.dp, nk.paperRaised).padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = nk.ink)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** "English / Hindi" -> primary line + secondary Hindi line. */
private fun splitBilingual(s: String): Pair<String, String?> {
    val i = s.indexOf(" / ")
    return if (i < 0) s to null else s.substring(0, i) to s.substring(i + 3)
}

/** Doodle button. Primary = highlighter-yellow box; outlined = paper box. Hindi after " / " becomes the second line. */
@Composable
fun BigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, outlined: Boolean = false,
    icon: ImageVector? = null,
) {
    val nk = Nk.palette
    val (en, hi) = splitBilingual(text)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val seed = text.hashCode()
    val fill = when { !enabled -> nk.marker1; outlined -> nk.paperRaised; else -> nk.highlight }
    val fg = when { !enabled -> nk.inkSoft; outlined -> nk.ink; else -> Color(0xFF1C1B19) }
    val border = if (!enabled) nk.marker3 else if (outlined) nk.ink else Color(0xFF1C1B19)
    Box(
        modifier.fillMaxWidth().padding(end = 6.dp, bottom = 6.dp)
            .graphicsLayer { if (pressed) { translationX = 3.dp.toPx(); translationY = 3.dp.toPx() } },
    ) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .then(if (enabled && !pressed) Modifier.markerShadow(seed + 3) else Modifier)
                .wobblyBorder(seed, border, 2.2.dp, fill)
                .clickable(src, null, enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) { Icon(icon, null, Modifier.size(26.dp), tint = fg); Spacer(Modifier.width(10.dp)) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(en, style = MaterialTheme.typography.titleMedium, color = fg, textAlign = TextAlign.Center)
                    if (hi != null) Text(hi, style = MaterialTheme.typography.labelMedium, color = fg, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** A selectable notebook row: tap to choose. Selection is a thicker outline, a tint and a tick, not colour alone. */
@Composable
fun NotebookRow(
    selected: Boolean, onClick: () -> Unit, seed: Int, modifier: Modifier = Modifier, wide: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val nk = Nk.palette
    val fill = if (selected) lerp(nk.paperRaised, nk.highlight, if (nk.dark) 0.3f else 0.45f) else nk.paperRaised
    Box((if (wide) modifier.fillMaxWidth() else modifier).padding(end = 5.dp, bottom = 5.dp)) {
        Row(
            (if (wide) Modifier.fillMaxWidth() else Modifier).heightIn(min = 56.dp)
                .markerShadow(seed, 3.dp, 10.dp)
                .wobblyBorder(seed, if (selected) nk.ink else nk.inkSoft, if (selected) 2.6.dp else 1.5.dp, fill, radius = 10.dp)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(if (wide) Modifier.weight(1f) else Modifier, verticalAlignment = Alignment.CenterVertically, content = content)
            if (selected) { Spacer(Modifier.width(8.dp)); Icon(DoodleIcons.Check, null, Modifier.size(24.dp), tint = nk.ink) }
        }
    }
}

/** Hand-ruled line under a row, on raised paper. */
@Composable
fun Modifier.ruledBottom(seed: Int): Modifier {
    val color = Nk.palette.marker3
    return drawBehind {
        drawPath(
            waveLinePath(0f, size.width, size.height - 1.dp.toPx(), seed, 0.8.dp.toPx(), 24.dp.toPx()),
            color, style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** One ruled row: [label] left, [value] right, a hand-ruled line underneath. */
@Composable
fun RuledRow(label: String, value: @Composable () -> Unit, modifier: Modifier = Modifier, seed: Int = label.hashCode()) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 36.dp).ruledBottom(seed).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Nk.palette.inkSoft, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        value()
    }
}
