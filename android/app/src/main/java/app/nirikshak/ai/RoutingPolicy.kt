package app.nirikshak.ai

import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Mode
import app.nirikshak.domain.Reason
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Task

/** Remote Config keys; defaults equal firebase/remoteconfig.template.json. */
data class RoutingConfig(
    val cloudModelName: String = "gemini-3.8-flash",
    val cloudLiteModelName: String = "gemini-3.5-flash-lite",
    val ondeviceModelCategory: String = "PREVIEW",
    val ondeviceConfThreshold: Double = 0.75,
    val criticalAlwaysCloud: Boolean = true,
    val secondOpinionSendImage: Boolean = false,
    val maxOndeviceTokensAndroid: Int = 3000,
    val maxOndeviceTokensWeb: Int = 6000,
    val capaTriggerFailCount: Int = 3,
    val defectTaxonomyVersion: String = "v1",
    val promptT1Version: String = "v1",
)

enum class Platform { android, web }

data class RouteInput(
    val task: Task,
    val platform: Platform,
    val online: Boolean,
    val tokensEst: Int,
    val needsCapability: Boolean = false,
    val forceCloud: Boolean = false,
)

data class RouteDecision(val mode: Mode, val reason: Reason)
data class SecondOpinionDecision(val secondOpinion: Boolean, val reason: Reason?)

enum class SchemaAction { RETRY_SHORT, CLOUD, NEEDS_REVIEW, NEEDS_REVIEW_QUEUE }
data class SchemaFailureDecision(val action: SchemaAction, val reason: Reason)

object RoutingPolicy {
    fun decide(i: RouteInput, cfg: RoutingConfig): RouteDecision {
        val budget = if (i.platform == Platform.android) cfg.maxOndeviceTokensAndroid else cfg.maxOndeviceTokensWeb
        val d = when {
            i.forceCloud -> RouteDecision(Mode.ONLY_IN_CLOUD, Reason.FORCED_CLOUD)
            i.needsCapability -> RouteDecision(Mode.ONLY_IN_CLOUD, Reason.CAPABILITY)
            i.tokensEst > budget -> RouteDecision(Mode.ONLY_IN_CLOUD, Reason.SIZE)
            i.task == Task.T3 || i.task == Task.T4 || i.task == Task.T6 ->
                RouteDecision(Mode.ONLY_IN_CLOUD, Reason.POLICY)
            else -> RouteDecision(Mode.PREFER_ON_DEVICE, Reason.DEFAULT_LOCAL)
        }
        return if (d.mode == Mode.ONLY_IN_CLOUD && !i.online) RouteDecision(Mode.QUEUE, Reason.OFFLINE_QUEUED) else d
    }

    fun afterT1(source: InferenceSource, confidence: Double, severity: Severity, cfg: RoutingConfig): SecondOpinionDecision =
        when {
            source != InferenceSource.ON_DEVICE -> SecondOpinionDecision(false, null)
            confidence < cfg.ondeviceConfThreshold -> SecondOpinionDecision(true, Reason.LOW_CONFIDENCE)
            severity == Severity.CRITICAL && cfg.criticalAlwaysCloud -> SecondOpinionDecision(true, Reason.CRITICAL)
            else -> SecondOpinionDecision(false, null)
        }

    fun onSchemaFailure(attempt: Int, online: Boolean, alreadyCloud: Boolean): SchemaFailureDecision = when {
        attempt <= 1 -> SchemaFailureDecision(SchemaAction.RETRY_SHORT, Reason.SCHEMA_RETRY)
        alreadyCloud -> SchemaFailureDecision(SchemaAction.NEEDS_REVIEW, Reason.SCHEMA_ESCALATE)
        online -> SchemaFailureDecision(SchemaAction.CLOUD, Reason.SCHEMA_ESCALATE)
        else -> SchemaFailureDecision(SchemaAction.NEEDS_REVIEW_QUEUE, Reason.SCHEMA_ESCALATE)
    }

    fun shouldQueueCapa(failCount: Int, threshold: Int, capaJobExists: Boolean): Boolean =
        failCount >= threshold && !capaJobExists
}
