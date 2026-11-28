package app.nirikshak.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nirikshak.R
import app.nirikshak.data.AppGraph
import app.nirikshak.data.InspectContext
import app.nirikshak.data.ModelState
import app.nirikshak.domain.InferenceSource
import app.nirikshak.ui.components.BigButton
import app.nirikshak.ui.components.EmptyView
import app.nirikshak.ui.components.SectionCard
import app.nirikshak.ui.components.SourceChip
import app.nirikshak.ui.components.Tag
import app.nirikshak.ui.theme.NkColors
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Join

@Composable
fun JoinScreen(graph: AppGraph) {
    val online by graph.online.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var code by rememberSaveable { mutableStateOf("DEMO-PLANT") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Inventory2, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(
            value = code, onValueChange = { code = it; error = null }, label = { Text("Invite code") }, singleLine = true,
            enabled = !loading, modifier = Modifier.fillMaxWidth(), isError = error != null,
        )
        Spacer(Modifier.height(16.dp))
        if (!online) {
            Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.WifiOff, null, tint = NkColors.Queued)
                Text(
                    "  Joining needs a network connection once. After that the app works offline.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 12.dp))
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
        Text("On-device model", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        SectionCard("Status") {
            val (label, color) = when (m.state) {
                ModelState.CHECKING -> "Checking" to NkColors.CloudNoLocal
                ModelState.UNAVAILABLE -> "Unavailable on this device" to NkColors.Fail
                ModelState.DOWNLOADABLE -> "Ready to download" to NkColors.Review
                ModelState.DOWNLOADING -> "Downloading" to NkColors.Cloud
                ModelState.AVAILABLE -> "Available" to NkColors.OnDevice
            }
            Tag(label, color)
            Spacer(Modifier.height(12.dp))
            if (m.state == ModelState.DOWNLOADING) {
                val p = m.progress
                if (p != null) {
                    LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth().height(8.dp))
                    Text("${(p * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                } else LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
            }
            if (m.state == ModelState.CHECKING) {
                LinearProgressIndicator(Modifier.fillMaxWidth()); Spacer(Modifier.height(12.dp))
            }
            LabeledValue("Base model", m.baseModelName ?: "not reported")
            LabeledValue("Warmed up", if (m.warmedUp) "Yes" else "No")
            m.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            actionError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
        }
        when (m.state) {
            ModelState.DOWNLOADABLE -> BigButton("Download model", { run { graph.downloadModel() } }, enabled = online && !busy)
            ModelState.AVAILABLE -> BigButton(if (m.warmedUp) "Warmed up" else "Warm up model", { run { graph.warmUpModel() } }, enabled = !busy && !m.warmedUp)
            ModelState.UNAVAILABLE -> BigButton("Check again", { run { graph.checkModel() } }, outlined = true, enabled = !busy)
            else -> {}
        }
        if (m.state == ModelState.DOWNLOADABLE && !online) {
            Text("Downloading the model needs a network connection.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard("What happens without it") {
            Text(
                "Without the on-device model, every label is read by the cloud model, so a photo is sent to the cloud and " +
                    "scans need a network. When the device is offline and has no local model, the scan is saved as REVIEW and " +
                    "the cloud reads it later.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.no_local_model_msg), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            SourceChip(InferenceSource.IN_CLOUD, "", ModelState.UNAVAILABLE)
        }
    }
}

@Composable
private fun LabeledValue(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- Setup

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(graph: AppGraph, onStart: () -> Unit) {
    val skus by graph.skus.collectAsStateWithLifecycle()
    val batches by graph.batches.collectAsStateWithLifecycle()
    val sel by graph.selection.collectAsStateWithLifecycle()
    val online by graph.online.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    if (skus.isEmpty() || batches.isEmpty()) {
        EmptyView(
            title = "No SKUs synced yet",
            body = if (online) "Sync once to download the SKU and batch catalogue." else "Connect to a network once to sync the SKU and batch catalogue.",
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Setup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("1. Line", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lines.forEach { l ->
                FilterChip(
                    selected = l == line,
                    onClick = {
                        batches.firstOrNull { it.line == l }?.let(::choose)
                    },
                    label = { Text(l, style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Text("2. SKU", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            skusOnLine.forEach { s ->
                FilterChip(
                    selected = s.id == skuId,
                    onClick = {
                        (batches.firstOrNull { it.line == line && it.skuId == s.id } ?: batches.firstOrNull { it.skuId == s.id })?.let(::choose)
                    },
                    label = { Text(s.name, style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.heightIn(min = 48.dp).fillMaxWidth(),
                )
            }
        }
        Text("3. Batch", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (batchChoices.isEmpty()) {
            Text("No batch for this line and SKU.", style = MaterialTheme.typography.bodyMedium)
        }
        batchChoices.forEach { b ->
            val selected = sel?.batchId == b.id
            Card(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable { choose(b) },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(b.id, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Shift ${b.shift} · pass ${b.passCount} · fail ${b.failCount} · review ${b.reviewCount}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (b.status == "hold") Tag("HOLD", NkColors.Fail)
                    else if (b.status == "released") Tag("RELEASED", NkColors.Pass)
                }
            }
        }
        BigButton(stringResource(R.string.action_start_inspecting), onClick = onStart, enabled = sel != null)
    }
}
