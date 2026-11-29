package app.nirikshak.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.nirikshak.R
import app.nirikshak.ui.doodle.Banner
import app.nirikshak.ui.doodle.DoodleIcons
import app.nirikshak.ui.doodle.PencilProgress
import app.nirikshak.ui.doodle.markerShadow
import app.nirikshak.ui.doodle.wobblyBorder
import app.nirikshak.ui.theme.Nk
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nirikshak.data.AppGraph
import app.nirikshak.data.EvalRow
import app.nirikshak.data.InspectionRecord
import app.nirikshak.data.cloudResolvedVerdict
import app.nirikshak.data.resolvedVerdict
import app.nirikshak.ui.EvalPath
import app.nirikshak.ui.EvalSummary
import app.nirikshak.ui.EvalViewModel
import app.nirikshak.ui.FakeAppGraph
import app.nirikshak.ui.components.BigButton
import app.nirikshak.ui.components.EmptyView
import app.nirikshak.ui.components.LoadingView
import app.nirikshak.ui.components.SectionCard
import app.nirikshak.ui.components.SourceChip
import app.nirikshak.ui.components.VerdictBadge
import app.nirikshak.ui.components.displaySource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- History

@Composable
fun HistoryScreen(graph: AppGraph, onOpen: (String) -> Unit) {
    val list by remember { graph.todayInspections() }.collectAsStateWithLifecycle(initialValue = null)
    val modelState by graph.model.collectAsStateWithLifecycle()
    val skus by graph.skus.collectAsStateWithLifecycle()
    val items = list
    when {
        items == null -> LoadingView("Loading today's inspections")
        items.isEmpty() -> EmptyView("No inspections yet today", "Packs you inspect will appear here with their verdict and sync state.", icon = DoodleIcons.Clock)
        else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Banner("Today · ${items.size} inspections") }
            items(items, key = { it.id }) { r -> HistoryRow(r, skus.firstOrNull { it.id == r.skuId }?.name ?: r.skuId, modelState.state, onOpen) }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HistoryRow(r: InspectionRecord, skuName: String, modelState: app.nirikshak.data.ModelState, onOpen: (String) -> Unit) {
    val nk = Nk.palette
    val seed = r.id.hashCode()
    Box(Modifier.fillMaxWidth().padding(end = 6.dp, bottom = 6.dp)) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 72.dp)
                .markerShadow(seed, 3.dp, 10.dp).wobblyBorder(seed, nk.ink, 1.6.dp, nk.paperRaised, radius = 10.dp)
                .clickable(onClickLabel = "Open inspection") { onOpen(r.id) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VerdictBadge(resolvedVerdict(r), seed = seed)
                Spacer(Modifier.weight(1f))
                Text(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(r.clientCreatedAt)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Text("$skuName · ${r.batchId}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                val d = displaySource(r)
                SourceChip(d.source, d.model, modelState, hasQueuedJob = d.queued)
                val label = if (r.synced) "Synced" else "Pending sync"
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "Sync state $label" }) {
                    Icon(
                        if (r.synced) DoodleIcons.Cloud else DoodleIcons.CloudOff, null, Modifier.size(20.dp),
                        tint = if (r.synced) nk.srcDevice else nk.srcQueued,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium)
                    if (r.synced) { Spacer(Modifier.width(2.dp)); Icon(DoodleIcons.Check, null, Modifier.size(16.dp), tint = nk.srcDevice) }
                }
            }
            r.secondOpinion?.let {
                Text(
                    when (it.status) { "done" -> r.cloudResolvedVerdict()?.let { v -> "Cloud read: ${v.name} (was REVIEW offline)" } ?: "Cloud second opinion received"; "error" -> "Cloud second opinion failed"; else -> "Cloud second opinion queued" },
                    style = MaterialTheme.typography.bodySmall, color = nk.inkSoft,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Eval

@Composable
fun EvalScreen(graph: AppGraph, vm: EvalViewModel) {
    val onDevice by vm.onDevice.collectAsStateWithLifecycle()
    val cloud by vm.cloud.collectAsStateWithLifecycle()
    val online by graph.online.collectAsStateWithLifecycle()
    val modelState by graph.model.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Banner("Evaluation (seed labels)")
        Text(
            "Runs the bundled synthetic seed labels through the same pipeline and compares with the known answers. " +
                "Not part of normal inspection.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        EvalPathCard("On-device preferred", onDevice, true, "Run on-device preferred", { vm.run(false) }, modelState.state)
        EvalPathCard(
            "Forced cloud", cloud, online, "Run forced cloud", { vm.run(true) }, modelState.state,
            disabledReason = if (!online) "Needs network." else null, outlined = true,
        )
    }
}

@Composable
private fun EvalPathCard(
    title: String, path: EvalPath, enabled: Boolean, button: String, onRun: () -> Unit,
    modelState: app.nirikshak.data.ModelState, disabledReason: String? = null, outlined: Boolean = false,
) {
    SectionCard(title) {
        BigButton(button, onRun, enabled = enabled && !path.running, outlined = outlined)
        disabledReason?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
        if (path.running) {
            Spacer(Modifier.height(10.dp))
            val p = if (path.total > 0) path.done.toFloat() / path.total else 0f
            PencilProgress(progress = p)
            Text("${path.done} / ${path.total}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        }
        path.error?.let { MessageRow(it, true) }
        path.rows?.let { rows ->
            if (rows.isEmpty()) { Text("No labels were evaluated.", Modifier.padding(top = 8.dp)); return@let }
            val s = EvalSummary.of(rows)
            Spacer(Modifier.height(12.dp))
            Summary("Field accuracy", s.fieldAccuracy?.let { pct(it) })
            Summary("Verdict accuracy", s.verdictAccuracy?.let { pct(it) })
            Summary("Median latency", s.medianMs?.let { formatLatency(it) })
            Summary("P90 latency", s.p90Ms?.let { formatLatency(it) })
            Spacer(Modifier.height(8.dp))
            HorizontalDivider()
            rows.forEach { EvalRowItem(it, modelState) }
        }
    }
}

private fun pct(d: Double) = String.format(Locale.US, "%.0f%%", d * 100)

@Composable
private fun Summary(label: String, value: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value ?: "n/a", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun EvalRowItem(r: EvalRow, modelState: app.nirikshak.data.ModelState) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.file, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            val ok = r.verdict == r.expectedVerdict
            val nk = Nk.palette
            Icon(if (ok) DoodleIcons.Check else DoodleIcons.Cross, if (ok) "Matches" else "Does not match", Modifier.size(18.dp), tint = if (ok) nk.stampPass else nk.stampFail)
            Spacer(Modifier.width(4.dp))
            Text(
                "${r.expectedVerdict.name} -> ${r.verdict?.name ?: "error"}",
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = if (ok) nk.stampPass else nk.stampFail,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${r.fieldsCorrect}/${r.fieldsTotal} fields", style = MaterialTheme.typography.bodySmall)
            Text(formatLatency(r.latencyMs), style = MaterialTheme.typography.bodySmall)
            SourceChip(r.inferenceSource, r.model, modelState)
        }
        r.error?.let { Text(it, color = Nk.palette.stampFail, style = MaterialTheme.typography.bodySmall) }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

// ---------------------------------------------------------------- About

@Composable
fun AboutScreen(graph: AppGraph, dark: Boolean, onDark: (Boolean) -> Unit, onEval: () -> Unit) {
    val forceCloud by graph.forceCloud.collectAsStateWithLifecycle()
    val online by graph.online.collectAsStateWithLifecycle()
    val cfg by graph.config.collectAsStateWithLifecycle()
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Banner("About Nirikshak")
        SectionCard("What it is") {
            Text(
                "Nirikshak is a quality-control inspector for food factories. It reads the label on a pack with an on-device " +
                    "model when it can and with a cloud model when it must. Plain rules, not the model, decide pass or fail. " +
                    "It keeps working with no network and syncs when it is back.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val user by graph.authUser.collectAsStateWithLifecycle()
        SectionCard("Account") {
            val u = user
            Text(
                when {
                    u == null -> "Not signed in"
                    u.isAnonymous -> "Demo account (anonymous)"
                    else -> listOfNotNull(u.displayName, u.email, u.phoneNumber).joinToString("\n").ifEmpty { "Signed in" }
                },
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            )
            if (u != null && u.providers.isNotEmpty()) {
                Text(
                    "Via " + u.providers.joinToString { when (it) { "google.com" -> "Google"; "password" -> "email"; "phone" -> "phone"; else -> it } },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            BigButton("Sign out / साइन आउट", { scope.launch { runCatching { graph.signOut() } } }, outlined = true)
        }
        SectionCard("Privacy") {
            Text(
                "Photos stay on this device by default. Cloud calls send extracted text only, unless your plant policy turns on " +
                    "sending the photo for a second opinion. Every result shows where it ran.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        SectionCard("Licence and source") {
            Text("Apache License 2.0", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "https://github.com/Bhavya-Dhoot/nirikshak",
                style = MaterialTheme.typography.bodyMedium, color = Nk.palette.srcCloud, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                modifier = Modifier.heightIn(min = 48.dp).clickable { uri.openUri("https://github.com/Bhavya-Dhoot/nirikshak") },
            )
        }
        SectionCard("Typeface") {
            var show by remember { mutableStateOf(false) }
            val context = LocalContext.current
            Text(
                "Hand lettering is set in Kalam by Indian Type Foundry, licensed under the SIL Open Font License 1.1.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Show or hide the Kalam licence") { show = !show },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (show) "Hide licence text" else "Show licence text", style = MaterialTheme.typography.labelLarge, color = Nk.palette.srcCloud)
            }
            if (show) {
                val text = remember { runCatching { context.resources.openRawResource(R.raw.kalam_ofl).bufferedReader().readText() }.getOrDefault("Licence text unavailable.") }
                Text(text, style = MaterialTheme.typography.bodySmall, color = Nk.palette.inkSoft)
            }
        }
        SectionCard("Appearance") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Dark theme (default, for dim floors)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(dark, onDark, colors = notebookSwitchColors())
            }
        }
        SectionCard("Routing config") {
            Text(
                "Cloud model: ${cfg.cloudModelName}\nConfidence threshold: ${cfg.ondeviceConfThreshold}\n" +
                    "Critical always cloud: ${cfg.criticalAlwaysCloud}\nSend photo for second opinion: ${cfg.secondOpinionSendImage}",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            BigButton("Refresh config", { scope.launch { runCatching { graph.refreshConfig() } } }, outlined = true, enabled = online)
        }
        SectionCard("Debug") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Force cloud (debug)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Sends every read to the cloud model, even when the on-device model is ready. For testing only.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(forceCloud, { graph.setForceCloud(it) }, colors = notebookSwitchColors())
            }
            Spacer(Modifier.height(8.dp))
            BigButton("Evaluation (seed labels)", onEval, outlined = true)
            if (graph is FakeAppGraph) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text("Demo build only (synthetic data)", style = MaterialTheme.typography.labelLarge, color = Nk.palette.srcQueued)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Simulate offline", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(!online, { graph.setOnline(!it) }, colors = notebookSwitchColors())
                }
                BigButton("Cycle model state", { graph.cycleModelState() }, outlined = true)
            }
        }
    }
}

@Composable
private fun notebookSwitchColors() = Nk.palette.let {
    SwitchDefaults.colors(
        checkedThumbColor = it.paper, checkedTrackColor = it.ink, checkedBorderColor = it.ink,
        uncheckedThumbColor = it.inkSoft, uncheckedTrackColor = it.marker1, uncheckedBorderColor = it.inkSoft,
    )
}
