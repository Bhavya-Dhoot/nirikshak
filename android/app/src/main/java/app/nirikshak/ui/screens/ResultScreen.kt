package app.nirikshak.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nirikshak.R
import app.nirikshak.data.AppGraph
import app.nirikshak.data.InspectStage
import app.nirikshak.data.InspectionRecord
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
import app.nirikshak.ui.components.SectionCard
import app.nirikshak.ui.components.SeverityTag
import app.nirikshak.ui.components.SourceChip
import app.nirikshak.ui.components.Tag
import app.nirikshak.ui.components.VerdictBadge
import app.nirikshak.ui.components.VerdictHeader
import app.nirikshak.ui.components.displaySource
import app.nirikshak.ui.theme.NkColors
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

const val LIVE_ID = "live"

/** id == LIVE_ID follows the inspection that is currently running; any other id is a stored inspection. */
@Composable
fun ResultScreen(graph: AppGraph, run: RunState, id: String, onNextPack: () -> Unit, onRetry: () -> Unit) {
    if (id != LIVE_ID) {
        InspectionDetail(graph, id, onNextPack)
        return
    }
    when (run) {
        RunState.Idle -> EmptyView("No inspection running", "Take a photo of a pack label to start.", actionLabel = "Back to camera", onAction = onNextPack)
        is RunState.Running -> RunningView(run.stage)
        is RunState.Failed -> ErrorView(run.message, onRetry)
        is RunState.Done -> InspectionDetail(graph, run.id, onNextPack)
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
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(Modifier.size(64.dp), strokeWidth = 6.dp)
        Spacer(Modifier.height(20.dp))
        Text(STAGES.first { it.first == stage }.second + "...", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.width(280.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val order = STAGES.map { it.first }
            val inference = setOf(InspectStage.RUNNING_ON_DEVICE, InspectStage.RUNNING_IN_CLOUD, InspectStage.SCHEMA_RETRY)
            STAGES.filter { it.first !in inference || it.first == stage }
                .forEach { (s, label) ->
                    val done = order.indexOf(s) < order.indexOf(stage)
                    Text(
                        (if (done) "✓  " else if (s == stage) "›  " else "    ") + label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (s == stage) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (s == stage) FontWeight.Bold else FontWeight.Normal,
                    )
                }
        }
    }
}

private data class Box1<T>(val v: T?)

@Composable
private fun InspectionDetail(graph: AppGraph, id: String, onNextPack: () -> Unit) {
    val box by remember(id) { graph.inspection(id).map { Box1(it) } }.collectAsStateWithLifecycle(initialValue = null)
    val rec = box?.v
    if (box == null) { LoadingView("Loading inspection"); return }
    if (rec == null) { EmptyView("Inspection not found", "It may not have synced to this device yet.", actionLabel = "Back", onAction = onNextPack); return }
    Detail(graph, rec, onNextPack)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Detail(graph: AppGraph, rec: InspectionRecord, onNextPack: () -> Unit) {
    val modelState by graph.model.collectAsStateWithLifecycle()
    val online by graph.online.collectAsStateWithLifecycle()
    val batch by remember(rec.batchId) { graph.batch(rec.batchId) }.collectAsStateWithLifecycle(initialValue = null)
    val skus by graph.skus.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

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
        VerdictHeader(rec.verdict, subtitle = "$skuName · ${rec.batchId}")

        FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val d = displaySource(rec)
            SourceChip(d.source, d.model, modelState.state, hasQueuedJob = d.queued, modifier = Modifier.align(Alignment.CenterVertically))
            if (d.source != InferenceSource.NONE && rec.inferenceSource != InferenceSource.NONE) {
                Text(formatLatency(rec.latencyMs), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterVertically))
            }
            SeverityTag(rec.severity, Modifier.align(Alignment.CenterVertically))
        }
        if (rec.createdOffline || !rec.synced) {
            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp), color = NkColors.Queued.copy(alpha = 0.22f)) {
                Text(
                    if (!rec.synced) "Saved offline. Will sync when the network is back." else "Saved offline. Now synced.",
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                )
            }
        }
        rec.confidence?.let {
            Text("Confidence ${(it * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        when {
                            c.pass -> Icons.Filled.CheckCircle
                            c.severity?.name == "REVIEW" -> Icons.Filled.Visibility
                            else -> Icons.Filled.Cancel
                        },
                        if (c.pass) "Passed" else "Failed",
                        tint = if (c.pass) NkColors.Pass else if (c.severity?.name == "REVIEW") NkColors.Review else NkColors.Fail,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.id.replace('_', ' '), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(c.evidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.height(48.dp)) {
                            Text("Class: " + (rec.defectClass?.let { DefectTaxonomy.label(it) } ?: "unclassified"))
                        }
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
                Text("Tap the class to override it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        noteError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

        hindi?.let { h ->
            SectionCard("हिंदी में / In Hindi") {
                Text(h.data, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SourceChip(h.inferenceSource, h.model, modelState.state)
                    Text(formatLatency(h.latencyMs), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        hindiError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

        // Actions
        OutlinedButton(
            onClick = { showNote = true }, enabled = !noteBusy,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            if (noteBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.EditNote, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_add_note), fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = {
                hindiBusy = true; hindiError = null
                scope.launch {
                    try { hindi = graph.explainHindi(rec.id) }
                    catch (e: OfflineException) { hindiError = e.message }
                    catch (e: Exception) { hindiError = e.message ?: "Could not explain." }
                    hindiBusy = false
                }
            },
            enabled = online && !hindiBusy,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            if (hindiBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.Translate, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_explain_hindi), fontWeight = FontWeight.SemiBold)
        }
        if (!online) {
            Text(
                "Explain in Hindi needs the cloud. It is disabled while offline.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BigButton(stringResource(R.string.action_next_pack), onNextPack)
        Spacer(Modifier.height(16.dp))
    }

    if (showNote) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNote = false },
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
                ) { Text("Classify and save") }
            },
            dismissButton = { TextButton({ showNote = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SecondOpinionCard(so: SecondOpinion, rec: InspectionRecord, online: Boolean, modelState: ModelState) {
    SectionCard("Cloud second opinion") {
        when (so.status) {
            "queued" -> {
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
                Spacer(Modifier.height(6.dp))
                Text(
                    if (online) "Waiting for the next sync." else "Waiting for network.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                SourceChip(InferenceSource.NONE, "", modelState, hasQueuedJob = true)
            }
            "running" -> {
                Text("Cloud second opinion running.", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            "error" -> Text("Cloud second opinion failed: ${so.error ?: "unknown error"}", color = MaterialTheme.colorScheme.error)
            else -> {
                val cloudVerdict = so.verdict
                FlowRow(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cloudVerdict != null) VerdictBadge(cloudVerdict, Modifier.align(Alignment.CenterVertically))
                    SourceChip(InferenceSource.IN_CLOUD, so.model.orEmpty(), modelState, Modifier.align(Alignment.CenterVertically))
                    so.latencyMs?.let { Text(formatLatency(it), style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.CenterVertically)) }
                }
                so.result?.let { r ->
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tag(r.recommendation.replace('_', ' '), if (r.recommendation == "ACCEPT") NkColors.Pass else if (r.recommendation == "HOLD_PACK") NkColors.Fail else NkColors.Review)
                        Text(
                            if (r.agreesWithDevice) "Cloud agrees with the device" else if (r.disagreements.isEmpty()) "Cloud read it fresh" else "Cloud disagrees on ${r.disagreements.size}",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(r.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    if (r.disagreements.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Text("Field", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Device", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Cloud", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        r.disagreements.forEach { d ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(d.field, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(d.deviceValue ?: "not read", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Color(0xFFF87171))
                                Text(d.yourValue ?: "not read", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Color(0xFF4ADE80))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (so.imageSent) "The photo was sent to the cloud for this read." else "Only extracted text was sent. The photo stayed on the device.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FieldRows(e: Extracted) {
    val rows = listOf(
        "Batch code" to e.batchCode, "Mfg date" to e.mfgDate, "Exp date" to e.expDate, "MRP" to e.mrp,
        "FSSAI licence" to e.fssaiLicence, "Net quantity" to e.netQty,
        "Veg mark" to e.vegMark.name, "Seal" to e.seal.name, "Legibility" to e.legibility.name,
    )
    rows.forEach { (k, v) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(k, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v ?: "not read", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = if (v == null) NkColors.Review else MaterialTheme.colorScheme.onSurface)
        }
    }
}

fun formatLatency(ms: Long): String = if (ms < 1000) "$ms ms" else String.format(java.util.Locale.US, "%.1f s", ms / 1000.0)

