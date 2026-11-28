package app.nirikshak.data

import android.graphics.Bitmap
import app.nirikshak.ai.RoutingConfig
import app.nirikshak.domain.Check
import app.nirikshak.domain.DefectClass
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Mode
import app.nirikshak.domain.Reason
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Sku
import app.nirikshak.domain.Verdict
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

// The one seam between UI (ui/, MainActivity) and everything else (ai/HybridRouter, Firestore, Remote Config,
// Auth, App Check). UI code only talks to AppGraph; it never imports Firebase or the AI SDK.
// Implementations: FirebaseAppGraph (real) and ui/FakeAppGraph (previews and UI development).
// Field names mirror docs/CONTRACT.md.

data class AuthUser(
    val uid: String, val isAnonymous: Boolean, val displayName: String?, val email: String?,
    val phoneNumber: String?, val providers: List<String>,
)

sealed interface PhoneStep {
    data class CodeSent(val verificationId: String) : PhoneStep
    /** Instant verification / auto-retrieval: already signed in. */
    data object Verified : PhoneStep
}

/** Sign-in failure with a short, human message (see AuthErrors). */
class AuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class AuthUser(
    val uid: String, val isAnonymous: Boolean, val displayName: String?, val email: String?,
    val phoneNumber: String?, val providers: List<String>,
)

sealed interface PhoneStep {
    data class CodeSent(val verificationId: String) : PhoneStep
    /** Instant verification / auto-retrieval: already signed in. */
    data object Verified : PhoneStep
}

/** Sign-in failure with a short, human message (see AuthErrors). */
class AuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class Session(val uid: String, val orgId: String, val role: String)

enum class ModelState { CHECKING, UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, AVAILABLE }

data class ModelStatus(
    val state: ModelState,
    val progress: Float? = null,          // 0..1 while DOWNLOADING
    val baseModelName: String? = null,    // as reported by the SDK, never invented
    val warmedUp: Boolean = false,
    val error: String? = null,
)

data class Batch(
    val id: String, val skuId: String, val line: String, val shift: String,
    val status: String, // open | hold | released
    val passCount: Int, val failCount: Int, val reviewCount: Int,
)

data class InspectContext(val batchId: String, val skuId: String, val line: String, val shift: String)

data class Disagreement(val field: String, val deviceValue: String?, val yourValue: String?)

data class SecondOpinionResult(
    val extracted: Extracted, val agreesWithDevice: Boolean, val disagreements: List<Disagreement>,
    val recommendation: String, // HOLD_PACK | REINSPECT | ACCEPT
    val reason: String,
)

data class SecondOpinion(
    val status: String, // queued | running | done | error
    val reason: String, // LOW_CONFIDENCE | CRITICAL | SCHEMA_ESCALATE | NO_LOCAL_MODEL
    val imageSent: Boolean,
    val queuedAt: Long,
    val result: SecondOpinionResult? = null,
    val checks: List<Check>? = null,
    val verdict: Verdict? = null,
    val severity: Severity? = null,
    val model: String? = null,
    val latencyMs: Long? = null,
    val completedAt: Long? = null,
    val error: String? = null,
)

data class InspectionRecord(
    val id: String, val batchId: String, val skuId: String, val line: String, val shift: String,
    val extracted: Extracted?, val checks: List<Check>, val verdict: Verdict, val severity: Severity,
    val confidence: Double?, val inferenceSource: InferenceSource, val model: String, val latencyMs: Long,
    val tokensEst: Int, val routingReason: Reason, val createdOffline: Boolean,
    val defectClass: DefectClass?, val note: String?, val secondOpinion: SecondOpinion?,
    val clientCreatedAt: Long,
    val synced: Boolean,            // false while Firestore has pending writes
    val localImagePath: String?,    // app-private file; never uploaded unless second_opinion_send_image
)

data class RouterRun<T>(
    val data: T, val inferenceSource: InferenceSource, val model: String, val latencyMs: Long,
    val mode: Mode, val reason: Reason, val tokensEst: Int,
)

enum class InspectStage { PREPARING, RUNNING_ON_DEVICE, RUNNING_IN_CLOUD, SCHEMA_RETRY, VALIDATING, SAVING }

data class EvalRow(
    val file: String, val skuId: String, val expectedVerdict: Verdict, val expectedFailedCheck: String?,
    val verdict: Verdict?, val failedChecks: List<String>, val fieldsCorrect: Int, val fieldsTotal: Int,
    val inferenceSource: InferenceSource, val model: String, val latencyMs: Long, val error: String?,
)

/** Thrown by cloud-only actions (e.g. Explain in Hindi) when offline; UI shows the reason. */
class OfflineException(message: String = "Needs network. Inspections continue on this device.") : Exception(message)

interface AppGraph {
    // Authentication (any provider). join() needs a signed-in user.
    val authUser: StateFlow<AuthUser?>
    suspend fun signInAnonymously()
    suspend fun signInWithEmail(email: String, password: String)
    suspend fun createAccountWithEmail(email: String, password: String)
    suspend fun sendPasswordReset(email: String)
    suspend fun signInWithGoogleIdToken(idToken: String)
    suspend fun startPhoneSignIn(phoneE164: String, activity: android.app.Activity): PhoneStep
    suspend fun confirmPhoneCode(verificationId: String, code: String)
    suspend fun signOut()

    // Authentication (any provider). join() needs a signed-in user.
    val authUser: StateFlow<AuthUser?>
    suspend fun signInAnonymously()
    suspend fun signInWithEmail(email: String, password: String)
    suspend fun createAccountWithEmail(email: String, password: String)
    suspend fun sendPasswordReset(email: String)
    suspend fun signInWithGoogleIdToken(idToken: String)
    suspend fun startPhoneSignIn(phoneE164: String, activity: android.app.Activity): PhoneStep
    suspend fun confirmPhoneCode(verificationId: String, code: String)
    suspend fun signOut()

    // Session
    val session: StateFlow<Session?>          // null until joined; restored from local storage on start
    val sessionLoading: StateFlow<Boolean>
    suspend fun join(inviteCode: String): Session   // requires authUser != null

    // Connectivity and config
    val online: StateFlow<Boolean>
    val config: StateFlow<RoutingConfig>      // Remote Config with in-app defaults
    suspend fun refreshConfig()
    val forceCloud: StateFlow<Boolean>        // debug/eval toggle, clearly labelled in UI
    fun setForceCloud(value: Boolean)

    // On-device model lifecycle
    val model: StateFlow<ModelStatus>
    suspend fun checkModel()
    suspend fun downloadModel()
    suspend fun warmUpModel()

    // Catalogue and selection (last choice remembered)
    val skus: StateFlow<List<Sku>>
    val batches: StateFlow<List<Batch>>
    val selection: StateFlow<InspectContext?>
    fun select(ctx: InspectContext)
    fun batch(batchId: String): Flow<Batch?>

    // Inspections
    fun todayInspections(): Flow<List<InspectionRecord>>
    fun inspection(id: String): Flow<InspectionRecord?>
    suspend fun inspect(image: Bitmap, ctx: InspectContext, onStage: (InspectStage) -> Unit = {}): InspectionRecord
    suspend fun addNote(inspectionId: String, note: String): RouterRun<DefectClass>   // T2, saves note + class
    suspend fun overrideDefectClass(inspectionId: String, cls: DefectClass)
    suspend fun explainHindi(inspectionId: String): RouterRun<String>                 // T6, throws OfflineException

    // Cloud job queue (drained in the foreground only)
    val pendingJobs: StateFlow<Int>
    val draining: StateFlow<Boolean>
    suspend fun syncNow()

    // Evaluation on the bundled seed labels (assets/seed)
    suspend fun runEval(forceCloud: Boolean, onProgress: (done: Int, total: Int) -> Unit): List<EvalRow>
}

interface AppGraphProvider { val graph: AppGraph }
