package app.nirikshak.data

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import app.nirikshak.ai.CallEnv
import app.nirikshak.ai.HybridRouter
import app.nirikshak.ai.ModelLifecycle
import app.nirikshak.ai.Prompts
import app.nirikshak.ai.RoutingConfig
import app.nirikshak.ai.RoutingEventSink
import app.nirikshak.ai.RoutingPolicy
import app.nirikshak.ai.Schemas
import app.nirikshak.domain.Check
import app.nirikshak.domain.DefectClass
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Sku
import app.nirikshak.domain.Validator
import app.nirikshak.domain.Verdict
import com.google.firebase.Firebase
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.ZoneId

/** The real [AppGraph]: wires Auth, Firestore, Remote Config, the hybrid router, the model lifecycle and the job queue. */
@OptIn(ExperimentalCoroutinesApi::class, PublicPreviewAPI::class)
class FirebaseAppGraph(private val app: Application) : AppGraph {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val prefs = app.getSharedPreferences("nirikshak", Context.MODE_PRIVATE)
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private val debug = (app.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
    private val connectivity = Connectivity(app)
    private val remote = RemoteConfigRepo(debug)
    private val auth = AuthRepo(app)
    private val images = ImageStore(app)
    private val repo = FirestoreRepo(Firebase.firestore, images)

    private val router = HybridRouter(
        prompts = Prompts(readAsset("prompts.json")),
        schemas = Schemas(readAsset("schemas.json")),
        events = RoutingEventSink { e -> auth.session.value?.let { repo.logEvent(it, e) } },
    )
    private val lifecycle = ModelLifecycle { router.onDeviceExtension(remote.config.value) }

    private val seedSkus: List<Sku> by lazy {
        json.decodeFromString(ListSerializer(Sku.serializer()), readAsset("seed/skus.json"))
    }

    override val session: StateFlow<Session?> = auth.session
    override val sessionLoading: StateFlow<Boolean> = auth.loading
    override val online: StateFlow<Boolean> = connectivity.online
    override val config: StateFlow<RoutingConfig> = remote.config
    private val _forceCloud = MutableStateFlow(false)
    override val forceCloud: StateFlow<Boolean> = _forceCloud.asStateFlow()
    override val model: StateFlow<ModelStatus> = lifecycle.state

    override val skus: StateFlow<List<Sku>> = auth.session
        .flatMapLatest { s -> if (s == null) flowOf(emptyList()) else repo.skus(s) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    override val batches: StateFlow<List<Batch>> = auth.session
        .flatMapLatest { s -> if (s == null) flowOf(emptyList()) else repo.batches(s) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _selection = MutableStateFlow(loadSelection())
    override val selection: StateFlow<InspectContext?> = _selection.asStateFlow()

    private val queue = CloudJobQueue(
        repo = repo, router = router, images = images, scope = scope,
        session = { auth.session.value }, env = { env() }, isForeground = { isForeground() },
        findSku = { s, id -> findSku(s, id) },
    )
    override val pendingJobs: StateFlow<Int> = queue.pendingJobs
    override val draining: StateFlow<Boolean> = queue.draining

    private val evalRunner = EvalRunner(app, router, { env(logEvents = false) }, { seedSkus })

    init {
        auth.restore()
        scope.launch { remote.refresh() }
        scope.launch { lifecycle.check() }
        // A different on-device model category means a different model: report its status again.
        scope.launch { remote.config.map { it.ondeviceModelCategory }.distinctUntilChanged().drop(1).collect { lifecycle.check() } }
        scope.launch {
            connectivity.regained.collect { ms ->
                auth.session.value?.let { if (ms >= MIN_OFFLINE_MS) repo.logOfflinePeriod(it, ms) }
                queue.requestDrain()
            }
        }
        scope.launch {
            queue.collectJobs(auth.session.flatMapLatest { s -> if (s == null) emptyFlow() else repo.jobs(s) })
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_START) queue.requestDrain()
        })
    }

    // ---------------------------------------------------------------- session / config / model

    override val authUser: StateFlow<AuthUser?> = auth.authUser
    override suspend fun signInAnonymously() = auth.signInAnonymously()
    override suspend fun signInWithEmail(email: String, password: String) = auth.signInWithEmail(email, password)
    override suspend fun createAccountWithEmail(email: String, password: String) = auth.createAccountWithEmail(email, password)
    override suspend fun sendPasswordReset(email: String) = auth.sendPasswordReset(email)
    override suspend fun signInWithGoogleIdToken(idToken: String) = auth.signInWithGoogleIdToken(idToken)
    override suspend fun startPhoneSignIn(phoneE164: String, activity: android.app.Activity): PhoneStep =
        auth.startPhoneSignIn(phoneE164, activity)
    override suspend fun confirmPhoneCode(verificationId: String, code: String) = auth.confirmPhoneCode(verificationId, code)
    override suspend fun signOut() = auth.signOut()

    override suspend fun join(inviteCode: String): Session = auth.join(inviteCode)
    override suspend fun refreshConfig() = remote.refresh()
    override fun setForceCloud(value: Boolean) { _forceCloud.value = value }
    override suspend fun checkModel() = lifecycle.check()
    override suspend fun downloadModel() = lifecycle.download()
    override suspend fun warmUpModel() = lifecycle.warmUp()

    override fun select(ctx: InspectContext) {
        _selection.value = ctx
        prefs.edit().putString("sel_batch", ctx.batchId).putString("sel_sku", ctx.skuId)
            .putString("sel_line", ctx.line).putString("sel_shift", ctx.shift).apply()
    }

    private fun loadSelection(): InspectContext? {
        val b = prefs.getString("sel_batch", null) ?: return null
        val sku = prefs.getString("sel_sku", null) ?: return null
        return InspectContext(b, sku, prefs.getString("sel_line", "") ?: "", prefs.getString("sel_shift", "") ?: "")
    }

    override fun batch(batchId: String): Flow<Batch?> =
        auth.session.flatMapLatest { s -> if (s == null) flowOf(null) else repo.batch(s, batchId) }

    // ---------------------------------------------------------------- inspections

    override fun todayInspections(): Flow<List<InspectionRecord>> = auth.session.flatMapLatest { s ->
        if (s == null) flowOf(emptyList()) else repo.todayInspections(s, startOfToday())
    }

    override fun inspection(id: String): Flow<InspectionRecord?> =
        auth.session.flatMapLatest { s -> if (s == null) flowOf(null) else repo.inspection(s, id) }

    /** [onStage] may be called from a background thread. */
    override suspend fun inspect(image: Bitmap, ctx: InspectContext, onStage: (InspectStage) -> Unit): InspectionRecord {
        onStage(InspectStage.PREPARING)
        val s = session.value ?: error("Join an organisation first.")
        val sku = findSku(s, ctx.skuId) ?: error("Unknown SKU ${ctx.skuId}")
        val id = repo.newInspectionId(s)
        val cfg = config.value
        val wasOnline = online.value
        val o = withContext(Dispatchers.Default) {
            images.save(id, image)
            router.extractT1(image, sku, env(refId = id), onStage)
        }

        onStage(InspectStage.VALIDATING)
        val ex = o.extracted
        val validation = ex?.let { Validator.validate(it, sku, LocalDate.now()) }
        val verdict = validation?.verdict ?: Verdict.NEEDS_REVIEW
        val severity = validation?.severity ?: Severity.NONE
        val now = System.currentTimeMillis()

        // Second-opinion job: a deferred cloud read (no reading) or a post-T1 escalation.
        val soReason: String?
        val soImage: Boolean
        if (ex == null) {
            soReason = o.jobReason
            soImage = true // the deferred read re-runs T1 in the cloud with the stored photo
        } else {
            val d = RoutingPolicy.afterT1(o.inferenceSource, ex.confidence, severity, cfg)
            soReason = if (d.secondOpinion) d.reason?.name else null
            soImage = cfg.secondOpinionSendImage
        }
        val so = soReason?.let { SecondOpinion("queued", it, soImage, now) }

        val rec = InspectionRecord(
            id = id, batchId = ctx.batchId, skuId = ctx.skuId, line = ctx.line, shift = ctx.shift,
            extracted = ex, checks = validation?.checks ?: emptyList(), verdict = verdict, severity = severity,
            confidence = ex?.confidence, inferenceSource = o.inferenceSource, model = o.model, latencyMs = o.latencyMs,
            tokensEst = o.tokensEst, routingReason = o.reason, createdOffline = !wasOnline,
            defectClass = null, note = null, secondOpinion = so, clientCreatedAt = now,
            synced = false, localImagePath = images.pathFor(id),
        )
        onStage(InspectStage.SAVING)
        repo.writeInspection(s, rec, cfg.promptT1Version, so?.let { JobSpec("secondOpinion", id, it.reason) })
        if (verdict == Verdict.FAIL) scope.launch { repo.queueCapaIfNeeded(s, ctx.batchId, cfg.capaTriggerFailCount) }
        return rec
    }

    override suspend fun addNote(inspectionId: String, note: String): RouterRun<DefectClass> {
        val s = session.value ?: error("Join an organisation first.")
        val run = router.classifyNote(note, env(refId = inspectionId))
        // source NONE: the class could not be computed (offline, no local model). Keep the note; leave the class unset.
        repo.setNote(s, inspectionId, note, if (run.inferenceSource == InferenceSource.NONE) null else run.data)
        return run
    }

    override suspend fun overrideDefectClass(inspectionId: String, cls: DefectClass) {
        val s = session.value ?: error("Join an organisation first.")
        repo.setDefectClass(s, inspectionId, cls)
    }

    override suspend fun explainHindi(inspectionId: String): RouterRun<String> {
        if (!online.value) throw OfflineException()
        val s = session.value ?: error("Join an organisation first.")
        val rec = repo.getInspection(s, inspectionId) ?: error("Inspection not found.")
        val skuName = findSku(s, rec.skuId)?.name ?: rec.skuId
        val failed = json.encodeToString(ListSerializer(Check.serializer()), rec.checks.filter { !it.pass })
        return router.explainHindi(failed, skuName, env(refId = inspectionId))
    }

    // ---------------------------------------------------------------- queue / eval

    override suspend fun syncNow() = queue.drain()

    override suspend fun runEval(forceCloud: Boolean, onProgress: (done: Int, total: Int) -> Unit): List<EvalRow> =
        evalRunner.run(forceCloud, onProgress)

    // ---------------------------------------------------------------- helpers

    private fun env(refId: String? = null, logEvents: Boolean = true) = CallEnv(
        online = online.value, forceCloud = forceCloud.value, model = model.value, cfg = config.value,
        foreground = isForeground(), logEvents = logEvents, refId = refId,
    )

    private fun isForeground() = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private suspend fun findSku(s: Session, id: String): Sku? =
        skus.value.firstOrNull { it.id == id }
            ?: try { repo.getSku(s, id) } catch (_: Exception) { null }
            ?: seedSkus.firstOrNull { it.id == id }

    private fun startOfToday(): Long = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun readAsset(path: String): String = app.assets.open(path).bufferedReader().use { it.readText() }

    private companion object { const val MIN_OFFLINE_MS = 1_000L }
}
