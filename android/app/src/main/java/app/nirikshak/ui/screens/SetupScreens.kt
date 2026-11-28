package app.nirikshak.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nirikshak.R
import app.nirikshak.data.AppGraph
import app.nirikshak.data.InspectContext
import app.nirikshak.data.ModelState
import app.nirikshak.domain.InferenceSource
import app.nirikshak.ui.components.BigButton
import app.nirikshak.ui.components.EmptyView
import app.nirikshak.ui.components.NotebookRow
import app.nirikshak.ui.components.SectionCard
import app.nirikshak.ui.components.SourceChip
import app.nirikshak.ui.components.Tag
import app.nirikshak.ui.doodle.Banner
import app.nirikshak.ui.doodle.DoodleIcons
import app.nirikshak.ui.doodle.NirikshakLogo
import app.nirikshak.ui.doodle.NoteInk
import app.nirikshak.ui.doodle.NotebookCover
import app.nirikshak.ui.doodle.NumberCircle
import app.nirikshak.ui.doodle.PencilProgress
import app.nirikshak.ui.doodle.StickyNote
import app.nirikshak.ui.doodle.wobblyBorder
import app.nirikshak.ui.theme.Nk
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------- Join

@Composable
fun JoinScreen(graph: AppGraph) {
    val online by graph.online.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("DEMO-PLANT") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        NotebookCover(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                NirikshakLogo(size = 88.dp, wordmark = true)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.tagline), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = code, onValueChange = { code = it; error = null }, label = { Text("Invite code") }, singleLine = true,
            enabled = !loading, modifier = Modifier.fillMaxWidth().padding(end = 6.dp), isError = error != null,
        )
        Spacer(Modifier.height(16.dp))
        if (!online) {
            StickyNote(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(DoodleIcons.CloudOff, null, Modifier.size(24.dp), tint = NoteInk)
                    Text(
                        "  Joining needs a network connection once. After that the app works offline.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        error?.let { MessageRow(it, true) }
        if (loading) PencilProgress(Modifier.padding(bottom = 12.dp))
        BigButton(
            if (loading) "Joining..." else stringResource(R.string.action_join),
            onClick = {
                loading = true; error = null
                scope.launch {
                    try { graph.join(code.trim()) } catch (e: Exception) { error = e.message ?: "Could not join." }
                    loading = false
                }
            },
            enabled = online && !loading && code.isNotBlank(),
        )
    }
}

// ---------------------------------------------------------------- Model

@Composable
fun ModelScreen(graph: AppGraph) {
    val m by graph.model.collectAsStateWithLifecycle()
    val online by graph.online.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val nk = Nk.palette
    var busy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }

    fun run(block: suspend () -> Unit) {
        busy = true; actionError = null
        scope.launch {
            try { block() } catch (e: Exception) { actionError = e.message ?: "Action failed" }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Banner("On-device model")
        SectionCard("Status") {
            val (label, color) = when (m.state) {
                ModelState.CHECKING -> "Checking" to nk.srcNoLocal
                ModelState.UNAVAILABLE -> "Unavailable on this device" to nk.stampFail
                ModelState.DOWNLOADABLE -> "Ready to download" to nk.stampReview
                ModelState.DOWNLOADING -> "Downloading" to nk.srcCloud
                ModelState.AVAILABLE -> "Available" to nk.srcDevice
            }
            val reading = when (m.state) {
                ModelState.CHECKING -> 0.06f
                ModelState.UNAVAILABLE -> 0f
                ModelState.DOWNLOADABLE -> 0.34f
                ModelState.DOWNLOADING -> 0.34f + 0.33f * (m.progress ?: 0f)
                ModelState.AVAILABLE -> if (m.warmedUp) 1f else 0.7f
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Gauge(reading, color, "Model readiness: $label")
                Spacer(Modifier.height(6.dp))
                Tag(label, color)
            }
            Spacer(Modifier.height(14.dp))
            val supported = m.state != ModelState.UNAVAILABLE
            CheckItem(
                when (m.state) { ModelState.CHECKING -> Mark.WAIT; ModelState.UNAVAILABLE -> Mark.NO; else -> Mark.YES },
                "Device can run the model",
            )
            CheckItem(
                when (m.state) {
                    ModelState.AVAILABLE -> Mark.YES
                    ModelState.DOWNLOADING -> Mark.WAIT
                    ModelState.UNAVAILABLE -> Mark.NO
                    else -> Mark.TODO
                },
                "Model downloaded",
            )
            CheckItem(if (m.warmedUp) Mark.YES else Mark.TODO, "Warmed up")
            if (m.state == ModelState.DOWNLOADING) {
                Spacer(Modifier.height(8.dp))
                PencilProgress(progress = m.progress)
                m.progress?.let { Text("${(it * 100).toInt()}%", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp)) }
            }
            if (m.state == ModelState.CHECKING) { Spacer(Modifier.height(8.dp)); PencilProgress() }
            Spacer(Modifier.height(8.dp))
            LabeledValue("Base model", m.baseModelName ?: "not reported")
            LabeledValue("Warmed up", if (m.warmedUp) "Yes" else "No")
            if (!supported) Spacer(Modifier.height(2.dp))
            m.error?.let { MessageRow(it, true) }
            actionError?.let { MessageRow(it, true) }
        }
        when (m.state) {
            ModelState.DOWNLOADABLE -> BigButton("Download model", { run { graph.downloadModel() } }, enabled = online && !busy)
            ModelState.AVAILABLE -> BigButton(if (m.warmedUp) "Warmed up" else "Warm up model", { run { graph.warmUpModel() } }, enabled = !busy && !m.warmedUp)
            ModelState.UNAVAILABLE -> BigButton("Check again", { run { graph.checkModel() } }, outlined = true, enabled = !busy)
            else -> {}
        }
        if (m.state == ModelState.DOWNLOADABLE && !online) {
            Text("Downloading the model needs a network connection.", style = MaterialTheme.typography.bodyMedium, color = nk.inkSoft)
        }
        StickyNote(Modifier.fillMaxWidth(), rotation = -0.7f, seed = 23) {
            Text("What happens without it", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Without the on-device model, every label is read by the cloud model, so a photo is sent to the cloud and " +
                    "scans need a network. When the device is offline and has no local model, the scan is saved as REVIEW and " +
                    "the cloud reads it later.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.no_local_model_msg), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            SourceChip(InferenceSource.IN_CLOUD, "", ModelState.UNAVAILABLE)
        }
        Spacer(Modifier.height(8.dp))
    }
}

private enum class Mark { YES, NO, WAIT, TODO }

/** Checklist line: doodle tick, cross, hourglass or an empty hand-drawn circle, then the label. */
@Composable
private fun CheckItem(mark: Mark, text: String) {
    val nk = Nk.palette
    val word = when (mark) { Mark.YES -> "done"; Mark.NO -> "not possible"; Mark.WAIT -> "in progress"; Mark.TODO -> "not yet" }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clearAndSetSemantics { contentDescription = "$text: $word" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            when (mark) {
                Mark.YES -> Icon(DoodleIcons.Check, null, Modifier.size(26.dp), tint = nk.stampPass)
                Mark.NO -> Icon(DoodleIcons.Cross, null, Modifier.size(26.dp), tint = nk.stampFail)
                Mark.WAIT -> Icon(DoodleIcons.Hourglass, null, Modifier.size(24.dp), tint = nk.ink)
                Mark.TODO -> Box(Modifier.size(20.dp).wobblyBorder(text.hashCode(), nk.inkSoft, 1.6.dp, radius = 10.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = nk.ink)
    }
}

/** Hand-drawn half-circle gauge with a needle. [value] is 0..1. */
@Composable
private fun Gauge(value: Float, color: Color, description: String) {
    val nk = Nk.palette
    Canvas(Modifier.size(width = 220.dp, height = 118.dp).clearAndSetSemantics { contentDescription = description }) {
        val w = size.width
        val stroke = 12.dp.toPx()
        val r = w / 2f - stroke
        val c = Offset(w / 2f, size.height - 12.dp.toPx())
        val tl = Offset(c.x - r, c.y - r)
        drawArc(nk.marker2, 180f, 180f, false, tl, Size(2 * r, 2 * r), style = Stroke(stroke, cap = StrokeCap.Round))
        if (value > 0f) drawArc(color, 180f, 180f * value.coerceIn(0f, 1f), false, tl, Size(2 * r, 2 * r), style = Stroke(stroke, cap = StrokeCap.Round))
        // ticks
        for (i in 0..10) {
            val a = PI.toFloat() + PI.toFloat() * i / 10f
            val r1 = r - stroke * 0.9f; val r2 = r1 - (if (i % 5 == 0) 9.dp.toPx() else 5.dp.toPx())
            drawLine(nk.ink, Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), Offset(c.x + cos(a) * r2, c.y + sin(a) * r2), 1.8.dp.toPx(), StrokeCap.Round)
        }
        val a = PI.toFloat() + PI.toFloat() * value.coerceIn(0f, 1f)
        val len = r - stroke * 1.9f
        drawLine(nk.ink, c, Offset(c.x + cos(a) * len, c.y + sin(a) * len), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(nk.ink, 6.dp.toPx(), c)
        drawCircle(nk.paperRaised, 2.5.dp.toPx(), c)
    }
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Nk.palette.inkSoft, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- Setup

@Composable
private fun StepHeader(n: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        NumberCircle(n)
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(graph: AppGraph, onStart: () -> Unit) {
    val skus by graph.skus.collectAsStateWithLifecycle()
    val batches by graph.batches.collectAsStateWithLifecycle()
    val sel by graph.selection.collectAsStateWithLifecycle()
    val online by graph.online.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val nk = Nk.palette

    if (skus.isEmpty() || batches.isEmpty()) {
        EmptyView(
            title = "No SKUs synced yet",
            body = if (online) "Sync once to download the SKU and batch catalogue." else "Connect to a network once to sync the SKU and batch catalogue.",
            icon = DoodleIcons.Pack,
            actionLabel = "Sync now", onAction = { scope.launch { runCatching { graph.syncNow() } } },
        )
        return
    }

    val lines = batches.map { it.line }.distinct().sorted()
    val line = sel?.line ?: lines.first()
    val skusOnLine = skus.filter { s -> batches.any { it.line == line && it.skuId == s.id } }.ifEmpty { skus }
    val skuId = sel?.skuId?.takeIf { id -> skusOnLine.any { it.id == id } } ?: skusOnLine.first().id
    val batchChoices = batches.filter { it.line == line && it.skuId == skuId }

    // Nothing remembered yet: preselect the first batch so one tap on Start is enough.
    androidx.compose.runtime.LaunchedEffect(sel == null, batches) {
        if (sel == null) batches.firstOrNull()?.let { graph.select(InspectContext(it.id, it.skuId, it.line, it.shift)) }
    }

    fun choose(b: app.nirikshak.data.Batch) = graph.select(InspectContext(b.id, b.skuId, b.line, b.shift))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Banner("Setup")
        StepHeader(1, "Line")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            lines.forEach { l ->
                NotebookRow(l == line, { batches.firstOrNull { it.line == l }?.let(::choose) }, l.hashCode(), wide = false) {
                    Text(l, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        StepHeader(2, "SKU")
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            skusOnLine.forEach { s ->
                NotebookRow(
                    s.id == skuId,
                    { (batches.firstOrNull { it.line == line && it.skuId == s.id } ?: batches.firstOrNull { it.skuId == s.id })?.let(::choose) },
                    s.id.hashCode(),
                ) {
                    Icon(DoodleIcons.Pack, null, Modifier.size(24.dp), tint = nk.ink)
                    Spacer(Modifier.width(10.dp))
                    Text(s.name, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        StepHeader(3, "Batch")
        if (batchChoices.isEmpty()) {
            Text("No batch for this line and SKU.", style = MaterialTheme.typography.bodyMedium)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            batchChoices.forEach { b ->
                NotebookRow(sel?.batchId == b.id, { choose(b) }, b.id.hashCode()) {
                    Column(Modifier.weight(1f)) {
                        Text(b.id, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Shift ${b.shift} · pass ${b.passCount} · fail ${b.failCount} · review ${b.reviewCount}",
                            style = MaterialTheme.typography.bodySmall, color = nk.inkSoft,
                        )
                    }
                    if (b.status == "hold") Tag("HOLD", nk.stampFail)
                    else if (b.status == "released") Tag("RELEASED", nk.stampPass)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        BigButton(stringResource(R.string.action_start_inspecting), onClick = onStart, enabled = sel != null)
    }
}
