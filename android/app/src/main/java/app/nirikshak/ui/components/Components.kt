package app.nirikshak.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nirikshak.R
import app.nirikshak.data.ModelState
import app.nirikshak.domain.CheckSeverity
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Verdict
import app.nirikshak.ui.theme.NkColors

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
        InferenceSource.ON_DEVICE -> Icons.Filled.PhoneAndroid
        InferenceSource.IN_CLOUD -> Icons.Filled.Cloud
        InferenceSource.NONE -> Icons.Filled.CloudQueue
    }
    Row(
        modifier
            .semantics { contentDescription = "Inference source: ${spec.text}" }
            .background(spec.color, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(14.dp), tint = Color.White)
        Spacer(Modifier.width(5.dp))
        Text(
            spec.text, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
    }
}

fun verdictColor(v: Verdict): Color = when (v) {
    Verdict.PASS -> NkColors.Pass
    Verdict.FAIL -> NkColors.Fail
    Verdict.NEEDS_REVIEW -> NkColors.Review
}

fun verdictIcon(v: Verdict): ImageVector = when (v) {
    Verdict.PASS -> Icons.Filled.CheckCircle
    Verdict.FAIL -> Icons.Filled.Cancel
    Verdict.NEEDS_REVIEW -> Icons.Filled.Visibility
}

@Composable
fun verdictWord(v: Verdict): String = when (v) {
    Verdict.PASS -> stringResource(R.string.verdict_pass_en) + " / " + stringResource(R.string.verdict_pass_hi)
    Verdict.FAIL -> stringResource(R.string.verdict_fail_en) + " / " + stringResource(R.string.verdict_fail_hi)
    Verdict.NEEDS_REVIEW -> stringResource(R.string.verdict_review_en) + " / " + stringResource(R.string.verdict_review_hi)
}

@Composable
fun verdictEnglish(v: Verdict): String = when (v) {
    Verdict.PASS -> stringResource(R.string.verdict_pass_en)
    Verdict.FAIL -> stringResource(R.string.verdict_fail_en)
    Verdict.NEEDS_REVIEW -> stringResource(R.string.verdict_review_en)
}

/** Compact pill: colour + icon + word. */
@Composable
fun VerdictBadge(verdict: Verdict, modifier: Modifier = Modifier) {
    val word = verdictWord(verdict)
    Row(
        modifier
            .semantics { contentDescription = "Verdict $word" }
            .background(verdictColor(verdict), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(verdictIcon(verdict), null, Modifier.size(18.dp), tint = Color.White)
        Spacer(Modifier.width(6.dp))
        Text(word, color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** Big header, readable from across a line. */
@Composable
fun VerdictHeader(verdict: Verdict, modifier: Modifier = Modifier, subtitle: String? = null) {
    val en = verdictEnglish(verdict)
    val hi = when (verdict) {
        Verdict.PASS -> stringResource(R.string.verdict_pass_hi)
        Verdict.FAIL -> stringResource(R.string.verdict_fail_hi)
        Verdict.NEEDS_REVIEW -> stringResource(R.string.verdict_review_hi)
    }
    Row(
        modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Verdict $en, $hi" }
            .background(verdictColor(verdict), RoundedCornerShape(20.dp))
            .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(verdictIcon(verdict), null, Modifier.size(72.dp), tint = Color.White)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(en, color = Color.White, fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Black)
            Text(hi, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun SeverityTag(severity: Severity?, modifier: Modifier = Modifier) {
    if (severity == null || severity == Severity.NONE) return
    val (text, color) = when (severity) {
        Severity.CRITICAL -> "CRITICAL" to NkColors.Fail
        Severity.MAJOR -> "MAJOR" to Color(0xFFC2410C)
        Severity.MINOR -> "MINOR" to Color(0xFF64748B)
        Severity.NONE -> return
    }
    Tag(text, color, modifier)
}

@Composable
fun SeverityTag(severity: CheckSeverity?, modifier: Modifier = Modifier) {
    if (severity == null) return
    val (text, color) = when (severity) {
        CheckSeverity.CRITICAL -> "CRITICAL" to NkColors.Fail
        CheckSeverity.MAJOR -> "MAJOR" to Color(0xFFC2410C)
        CheckSeverity.MINOR -> "MINOR" to Color(0xFF64748B)
        CheckSeverity.REVIEW -> "REVIEW" to NkColors.Review
    }
    Tag(text, color, modifier)
}

@Composable
fun Tag(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
        modifier = modifier.background(color, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
    )
}

@Composable
fun OfflineBanner(pendingJobs: Int, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(NkColors.Queued)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { contentDescription = "Offline banner" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.WifiOff, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            pluralStringResource(R.plurals.offline_banner, pendingJobs, pendingJobs),
            color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
        )
    }
}

/** Global top header: online state, pending cloud jobs, Sync now. */
@Composable
fun GlobalHeader(
    online: Boolean, pendingJobs: Int, draining: Boolean, onSync: () -> Unit, modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp).height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(10.dp).background(if (online) NkColors.Pass else NkColors.Queued, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(if (online) "Online" else "Offline", style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.weight(1f))
        Text(
            "$pendingJobs pending",
            style = MaterialTheme.typography.labelLarge,
            color = if (pendingJobs > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { contentDescription = "$pendingJobs cloud jobs pending" },
        )
        TextButton(onClick = onSync, enabled = online && !draining, modifier = Modifier.height(48.dp)) {
            if (draining) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.Sync, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_sync_now))
        }
    }
}

@Composable
fun LoadingView(label: String = "Loading", modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EmptyView(
    title: String, body: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Filled.ErrorOutline,
    actionLabel: String? = null, onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction, modifier = Modifier.height(48.dp)) { Text(actionLabel) }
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

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, outlined: Boolean = false) {
    val m = modifier.fillMaxWidth().height(56.dp)
    if (outlined) OutlinedButton(onClick, m, enabled) { Text(text, fontWeight = FontWeight.SemiBold) }
    else Button(onClick, m, enabled) { Text(text, fontWeight = FontWeight.SemiBold) }
}
