package app.nirikshak.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nirikshak.R
import app.nirikshak.data.AppGraph
import app.nirikshak.data.InspectStage
import app.nirikshak.data.InspectionRecord
import app.nirikshak.data.cloudResolvedVerdict
import app.nirikshak.data.resolvedVerdict
import app.nirikshak.data.ModelState
import app.nirikshak.data.OfflineException
import app.nirikshak.data.RouterRun
import app.nirikshak.data.SecondOpinion
import app.nirikshak.domain.DefectClass
import app.nirikshak.domain.DefectTaxonomy
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.ui.RunState
import app.nirikshak.ui.components.BigButton
import app.nirikshak.ui.components.EmptyView
import app.nirikshak.ui.components.ErrorView
import app.nirikshak.ui.components.LoadingView
import app.nirikshak.ui.components.RuledRow
import app.nirikshak.ui.components.SectionCard
import app.nirikshak.ui.components.SeverityTag
import app.nirikshak.ui.components.SourceChip
import app.nirikshak.ui.components.Tag
import app.nirikshak.ui.components.VerdictBadge
import app.nirikshak.ui.components.VerdictHeader
import app.nirikshak.ui.components.displaySource
import app.nirikshak.ui.components.ruledBottom
import app.nirikshak.ui.doodle.DoodleIcons
import app.nirikshak.ui.doodle.FatArrow
import app.nirikshak.ui.doodle.HourglassSpinner
import app.nirikshak.ui.doodle.PencilProgress
import app.nirikshak.ui.doodle.StickyNote
import app.nirikshak.ui.doodle.highlighter
import app.nirikshak.ui.doodle.wobblyBorder
import app.nirikshak.ui.theme.Nk
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

const val LIVE_ID = "live"

/** id == LIVE_ID follows the inspection that is currently running; any other id is a stored inspection. */
@Composable
fun ResultScreen(graph: AppGraph, run: RunState, id: String, onNextPack: () -> Unit, onRetry: () -> Unit) {
    if (id != LIVE_ID) {
        InspectionDetail(graph, id, onNextPack, arrive = false)
        return
    }
    when (run) {
        RunState.Idle -> EmptyView("No inspection running", "Take a photo of a pack label to start.", icon = DoodleIcons.Camera, actionLabel = "Back to camera", onAction = onNextPack)
        is RunState.Running -> RunningView(run.stage)
        is RunState.Failed -> ErrorView(run.message, onRetry)
        // The stamp thunk plays only for the result that has just arrived.
        is RunState.Done -> InspectionDetail(graph, run.id, onNextPack, arrive = true)
    }
}

private val STAGES = listOf(
    InspectStage.PREPARING to "Preparing photo",
    InspectStage.RUNNING_ON_DEVICE to "Reading label on-device",
    InspectStage.RUNNING_IN_CLOUD to "Reading label in cloud",
    InspectStage.SCHEMA_RETRY to "Retrying with a shorter prompt",
    InspectStage.VALIDATING to "Checking rules",
    InspectStage.SAVING to "Saving",
)

@Composable
private fun RunningView(stage: InspectStage) {
    val nk = Nk.palette
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        HourglassSpinner(size = 72.dp)
        Spacer(Modifier.height(16.dp))
        Text(STAGES.first { it.first == stage }.second + "...", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(14.dp))
        PencilProgress(Modifier.width(280.dp))
        Spacer(Modifier.height(18.dp))
        Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val order = STAGES.map { it.first }
            val inference = setOf(InspectStage.RUNNING_ON_DEVICE, InspectStage.RUNNING_IN_CLOUD, InspectStage.SCHEMA_RETRY)
            STAGES.filter { it.first !in inference || it.first == stage }
                .forEach { (s, label) ->
                    val done = order.indexOf(s) < order.indexOf(stage)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            if (done) Icon(DoodleIcons.Check, "Done", Modifier.size(22.dp), tint = nk.stampPass)
                            else if (s == stage) Icon(DoodleIcons.Arrow, "In progress", Modifier.size(22.dp), tint = nk.ink)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            label, style = MaterialTheme.typography.bodyMedium,
                            color = if (s == stage) nk.ink else nk.inkSoft,
                            fontWeight = if (s == stage) FontWeight.Bold else FontWeight.Normal,
                        )
                    }
                }
        }
    }
}

private data class Box1<T>(val v: T?)

@Composable
private fun InspectionDetail(graph: AppGraph, id: String, onNextPack: () -> Unit, arrive: Boolean) {
    val box by remember(id) { graph.inspection(id).map { Box1(it) } }.collectAsStateWithLifecycle(initialValue = null)
    val rec = box?.v
    if (box == null) { LoadingView("Loading inspection"); return }
    if (rec == null) { EmptyView("Inspection not found", "It may not have synced to this device yet.", actionLabel = "Back", onAction = onNextPack); return }
    Detail(graph, rec, onNextPack, arrive)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Detail(graph: AppGraph, rec: InspectionRecord, onNextPack: () -> Unit, arrive: Boolean) {
    val modelState by graph.model.collectAsStateWithLifecycle()
    val online by graph.online.collectAsStateWithLifecycle()
    val batch by remember(rec.batchId) { graph.batch(rec.batchId) }.collectAsStateWithLifecycle(initialValue = null)
    val skus by graph.skus.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val nk = Nk.palette

    var showNote by remember { mutableStateOf(false) }
    var noteBusy by remember { mutableStateOf(false) }
    var noteRun by remember(rec.id) { mutableStateOf<RouterRun<DefectClass>?>(null) }
    var noteError by remember(rec.id) { mutableStateOf<String?>(null) }
    var hindiBusy by remember { mutableStateOf(false) }
    var hindi by remember(rec.id) { mutableStateOf<RouterRun<String>?>(null) }
    var hindiError by remember(rec.id) { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (batch?.status == "hold") HoldBanner(rec.batchId)

        val skuName = skus.firstOrNull { it.id == rec.skuId }?.name ?: rec.skuId
        VerdictHeader(
            resolvedVerdict(rec), arrive = arrive,
            subtitle = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$skuName · ", style = MaterialTheme.typography.bodyLarge)
                    // the one thing that matters on this page: which batch the pack belongs to
                    Text(rec.batchId, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.highlighter(rec.id.hashCode()).padding(horizontal = 4.dp))
                }
            },
        )

        FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val d = displaySource(rec)
            SourceChip(d.source, d.model, modelState.state, hasQueuedJob = d.queued, modifier = Modifier.align(Alignment.CenterVertically))
            if (d.source != InferenceSource.NONE && rec.inferenceSource != InferenceSource.NONE) {
                Text(formatLatency(rec.latencyMs), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically))
            }
            SeverityTag(rec.severity, Modifier.align(Alignment.CenterVertically))
        }
        if (rec.createdOffline) {
            StickyNote(Modifier.fillMaxWidth(), rotation = 0.8f, seed = 37) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(DoodleIcons.CloudOff, null, Modifier.size(22.dp), tint = app.nirikshak.ui.doodle.NoteInk)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (!rec.synced) "Saved offline. Will sync when the network is back." else "Saved offline. Now synced.",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        rec.confidence?.let {
            Text("Confidence ${(it * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, color = nk.inkSoft)
        }

        rec.secondOpinion?.let { SecondOpinionCard(it, rec, online, modelState.state) }

        val cloudRead = rec.extracted == null && rec.secondOpinion?.status == "done"
        val shownEx = rec.extracted ?: if (cloudRead) rec.secondOpinion?.result?.extracted else null
        val shownChecks = if (rec.checks.isEmpty() && cloudRead) rec.secondOpinion?.checks.orEmpty() else rec.checks
        SectionCard(if (cloudRead) "Extracted fields (read by cloud)" else "Extracted fields") {
            if (shownEx == null) Text("Nothing could be read on this device yet.", style = MaterialTheme.typography.bodyMedium)
            else FieldRows(shownEx)
        }

        SectionCard(if (cloudRead) "Checks (on the cloud reading)" else "Checks") {
            if (shownChecks.isEmpty()) {
                Text("No checks ran. The cloud will read this pack when the network is back.", style = MaterialTheme.typography.bodyMedium)
            } else shownChecks.forEach { c ->
                val review = c.severity?.name == "REVIEW"
                Row(Modifier.fillMaxWidth().ruledBottom(c.id.hashCode()).padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        when { c.pass -> DoodleIcons.Check; review -> DoodleIcons.Eye; else -> DoodleIcons.Cross },
                        if (c.pass) "Passed" else if (review) "Needs review" else "Failed",
                        tint = if (c.pass) nk.stampPass else if (review) nk.stampReview else nk.stampFail,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.id.replace('_', ' '), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(c.evidence, style = MaterialTheme.typography.bodySmall, color = nk.inkSoft)
                    }
                    SeverityTag(c.severity)
                }
            }
        }

        // Defect note and class
        if (rec.note != null || noteRun != null) {
            SectionCard("Defect note") {
                rec.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        OutlineChipButton("Class: " + (rec.defectClass?.let { DefectTaxonomy.label(it) } ?: "unclassified")) { menuOpen = true }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            DefectTaxonomy.classes.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(DefectTaxonomy.label(c)) },
                                    onClick = { menuOpen = false; scope.launch { runCatching { graph.overrideDefectClass(rec.id, c) } } },
                                )
                            }
                        }
                    }
                    noteRun?.let { SourceChip(it.inferenceSource, it.model, modelState.state) }
                }
                Text("Tap the class to override it.", style = MaterialTheme.typography.bodySmall, color = nk.inkSoft)
            }
        }
        noteError?.let { MessageRow(it, true) }

        hindi?.let { h ->
            SectionCard("हिंदी में / In Hindi") {
                Text(h.data, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SourceChip(h.inferenceSource, h.model, modelState.state)
                    Text(formatLatency(h.latencyMs), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        hindiError?.let { MessageRow(it, true) }

        // Actions
        BigButton(stringResource(R.string.action_add_note), { showNote = true }, outlined = true, enabled = !noteBusy, icon = DoodleIcons.Pencil)
        if (noteBusy) PencilProgress()
        BigButton(
            stringResource(R.string.action_explain_hindi),
            {
                hindiBusy = true; hindiError = null
                scope.launch {
                    try { hindi = graph.explainHindi(rec.id) }
                    catch (e: OfflineException) { hindiError = e.message }
                    catch (e: Exception) { hindiError = e.message ?: "Could not explain." }
                    hindiBusy = false
                }
            },
            outlined = true, enabled = online && !hindiBusy, icon = DoodleIcons.Translate,
        )
        if (hindiBusy) PencilProgress()
        if (!online) {
            Text(
                "Explain in Hindi needs the cloud. It is disabled while offline.",
                style = MaterialTheme.typography.bodySmall, color = nk.inkSoft,
            )
        }
        BigButton(stringResource(R.string.action_next_pack), onNextPack, icon = DoodleIcons.Arrow)
        Spacer(Modifier.height(16.dp))
    }

    if (showNote) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNote = false },
            containerColor = nk.paperRaised, titleContentColor = nk.ink, textContentColor = nk.ink,
            title = { Text("Add defect note") },
            text = {
                OutlinedTextField(
                    text, { text = it }, label = { Text("What do you see?") }, minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        showNote = false; noteBusy = true; noteError = null
                        val t = text.trim()
                        scope.launch {
                            try { noteRun = graph.addNote(rec.id, t) }
                            catch (e: Exception) { noteError = e.message ?: "Could not classify the note." }
                            noteBusy = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Classify and save") }
            },
            dismissButton = { TextButton({ showNote = false }, Modifier.heightIn(min = 48.dp)) { Text("Cancel") } },
        )
    }
}

/** Small outlined button that opens a menu. */
@Composable
private fun OutlineChipButton(text: String, onClick: () -> Unit) {
    val nk = Nk.palette
    Box(
        Modifier.heightIn(min = 48.dp).padding(end = 4.dp)
            .wobblyBorder(text.hashCode(), nk.ink, 1.8.dp, nk.paperRaised, radius = 10.dp)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SecondOpinionCard(so: SecondOpinion, rec: InspectionRecord, online: Boolean, modelState: ModelState) {
    val nk = Nk.palette
    SectionCard("Cloud second opinion") {
        when (so.status) {
            "queued" -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(DoodleIcons.Hourglass, null, Modifier.size(26.dp), tint = nk.srcQueued)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (so.reason) {
                            "CRITICAL" -> stringResource(R.string.second_opinion_critical)
                            "LOW_CONFIDENCE" -> "Low confidence. Cloud second opinion queued."
                            "SCHEMA_ESCALATE" -> "Label could not be read reliably. Cloud second opinion queued."
                            "NO_LOCAL_MODEL" -> "No on-device model while offline. Cloud read queued."
                            else -> "Cloud second opinion queued."
                        },
                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (online) "Waiting for the next sync." else "Waiting for network.",
                    style = MaterialTheme.typography.bodySmall, color = nk.inkSoft,
                )
                Spacer(Modifier.height(8.dp))
                SourceChip(InferenceSource.NONE, "", modelState, hasQueuedJob = true)
            }
            "running" -> {
                Text("Cloud second opinion running.", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                PencilProgress()
            }
            "error" -> MessageRow("Cloud second opinion failed: ${so.error ?: "unknown error"}", true)
            else -> {
                val cloudVerdict = so.verdict
                FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (cloudVerdict != null) VerdictBadge(cloudVerdict, Modifier.align(Alignment.CenterVertically))
                    SourceChip(InferenceSource.IN_CLOUD, so.model.orEmpty(), modelState, Modifier.align(Alignment.CenterVertically))
                    so.latencyMs?.let { Text(formatLatency(it), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically)) }
                }
                so.result?.let { r ->
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tag(r.recommendation.replace('_', ' '), if (r.recommendation == "ACCEPT") nk.stampPass else if (r.recommendation == "HOLD_PACK") nk.stampFail else nk.stampReview)
                        Text(
                            if (r.agreesWithDevice) "Cloud agrees with the device" else if (r.disagreements.isEmpty()) "Cloud read it fresh" else "Cloud disagrees on ${r.disagreements.size}",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                        )
                    }
                    Text(r.reason, style = MaterialTheme.typography.bodySmall, color = nk.inkSoft, modifier = Modifier.padding(top = 4.dp))
                    if (r.disagreements.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        r.disagreements.forEach { d ->
                            Text(d.field, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                DiffBox("DEVICE", d.deviceValue, nk.stampFail, false, Modifier.weight(1f))
                                FatArrow(Modifier.padding(horizontal = 4.dp).size(40.dp, 24.dp), seed = d.field.hashCode())
                                DiffBox("CLOUD", d.yourValue, nk.stampPass, true, Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (so.imageSent) "The photo was sent to the cloud for this read." else "Only extracted text was sent. The photo stayed on the device.",
                    style = MaterialTheme.typography.bodySmall, color = nk.inkSoft,
                )
            }
        }
    }
}

/** One side of the device-vs-cloud diff: a labelled box. Wrong values are struck through and carry a cross. */
@Composable
private fun DiffBox(label: String, value: String?, color: androidx.compose.ui.graphics.Color, good: Boolean, modifier: Modifier) {
    val nk = Nk.palette
    Column(modifier.wobblyBorder(label.hashCode() + (value?.hashCode() ?: 0), color, 1.8.dp, nk.paperRaised, radius = 8.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (good) DoodleIcons.Check else DoodleIcons.Cross, null, Modifier.size(16.dp), tint = color)
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = nk.inkSoft)
        }
        Text(
            value ?: "not read", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            textDecoration = if (!good && value != null) TextDecoration.LineThrough else null,
            fontStyle = if (value == null) FontStyle.Italic else null,
        )
    }
}

@Composable
private fun FieldRows(e: Extracted) {
    val nk = Nk.palette
    val rows = listOf(
        "Batch code" to e.batchCode, "Mfg date" to e.mfgDate, "Exp date" to e.expDate, "MRP" to e.mrp,
        "FSSAI licence" to e.fssaiLicence, "Net quantity" to e.netQty,
        "Veg mark" to e.vegMark.name, "Seal" to e.seal.name, "Legibility" to e.legibility.name,
    )
    rows.forEach { (k, v) ->
        RuledRow(k, {
            if (v == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(DoodleIcons.Flag, null, Modifier.size(16.dp), tint = nk.stampReview)
                    Spacer(Modifier.width(4.dp))
                    Text("not read", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic)
                }
            } else Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        })
    }
}

fun formatLatency(ms: Long): String = if (ms < 1000) "$ms ms" else String.format(java.util.Locale.US, "%.1f s", ms / 1000.0)
