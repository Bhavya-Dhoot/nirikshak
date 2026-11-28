package app.nirikshak.ui

import android.content.Context
import android.graphics.Bitmap
import app.nirikshak.ai.RoutingConfig
import app.nirikshak.ai.RoutingPolicy
import app.nirikshak.data.AppGraph
import app.nirikshak.data.AuthException
import app.nirikshak.data.AuthUser
import app.nirikshak.data.PhoneStep
import app.nirikshak.data.Batch
import app.nirikshak.data.Disagreement
import app.nirikshak.data.EvalRow
import app.nirikshak.data.InspectContext
import app.nirikshak.data.InspectStage
import app.nirikshak.data.InspectionRecord
import app.nirikshak.data.ModelState
import app.nirikshak.data.ModelStatus
import app.nirikshak.data.OfflineException
import app.nirikshak.data.RouterRun
import app.nirikshak.data.SecondOpinion
import app.nirikshak.data.SecondOpinionResult
import app.nirikshak.data.Session
import app.nirikshak.domain.DefectClass
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Legibility
import app.nirikshak.domain.Mode
import app.nirikshak.domain.Reason
import app.nirikshak.domain.Seal
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Sku
import app.nirikshak.domain.Validator
import app.nirikshak.domain.VegMark
import app.nirikshak.domain.Verdict
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlin.random.Random

/**
 * Synthetic AppGraph so the UI runs without Firebase. Nothing here talks to a network or a model.
 * Behaviour is scripted: scans cycle through PASS / FAIL / CRITICAL / low-confidence scenarios.
 */
class FakeAppGraph(context: Context) : AppGraph {
    private val prefs = context.applicationContext.getSharedPreferences("fake_graph", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val drainLock = Mutex()
    private val rnd = Random(7)

    // Session
    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session.asStateFlow()
    private val _sessionLoading = MutableStateFlow(true)
    override val sessionLoading: StateFlow<Boolean> = _sessionLoading.asStateFlow()

    // Authentication (synthetic): remembers the signed-in identity across restarts
    private val _authUser = MutableStateFlow<AuthUser?>(null)
    override val authUser: StateFlow<AuthUser?> = _authUser.asStateFlow()

    private suspend fun needNet() { delay(600); if (!_online.value) throw AuthException("No network. Sign-in needs a connection.") }
    private fun setUser(u: AuthUser) { prefs.edit().putString("auth", listOf(u.uid, u.isAnonymous, u.displayName ?: "", u.email ?: "", u.phoneNumber ?: "", u.providers.joinToString(",")).joinToString("|")).apply(); _authUser.value = u }

    override suspend fun signInAnonymously() { needNet(); setUser(AuthUser("fake-uid", true, null, null, null, emptyList())) }
    override suspend fun signInWithEmail(email: String, password: String) {
        needNet()
        if (password != "password1") throw AuthException("Wrong email or password.")
        setUser(AuthUser("fake-uid", false, null, email.trim(), null, listOf("password")))
    }
    override suspend fun createAccountWithEmail(email: String, password: String) {
        needNet()
        if (email.trim().startsWith("taken@")) throw AuthException("That email already has an account. Sign in instead.")
        setUser(AuthUser("fake-uid", false, null, email.trim(), null, listOf("password")))
    }
    override suspend fun sendPasswordReset(email: String) { needNet() }
    override suspend fun signInWithGoogleIdToken(idToken: String) {
        needNet(); setUser(AuthUser("fake-uid", false, "Demo Inspector", "inspector@example.com", null, listOf("google.com")))
    }
    override suspend fun startPhoneSignIn(phoneE164: String, activity: android.app.Activity): PhoneStep {
        needNet(); return PhoneStep.CodeSent("fake-verification")
    }
    override suspend fun confirmPhoneCode(verificationId: String, code: String) {
        needNet()
        if (code != "123456") throw AuthException("That code is not correct.")
        setUser(AuthUser("fake-uid", false, null, null, "+919999900001", listOf("phone")))
    }
    override suspend fun signOut() {
        prefs.edit().remove("auth").remove("joined").apply()
        _authUser.value = null; _session.value = null
    }

    override suspend fun join(inviteCode: String): Session {
        delay(900)
        if (_authUser.value == null) throw IllegalStateException("Sign in first.")
        if (!_online.value) throw OfflineException("Joining needs a network connection once.")
        if (inviteCode.trim().uppercase() != "DEMO-PLANT") throw IllegalArgumentException("Invite code not recognised.")
        val s = Session("fake-uid", "demo-plant", "inspector")
        prefs.edit().putBoolean("joined", true).apply()
        _session.value = s
        return s
    }

    // Connectivity and config
    private val _online = MutableStateFlow(true)
    override val online: StateFlow<Boolean> = _online.asStateFlow()
    private val _config = MutableStateFlow(RoutingConfig())
    override val config: StateFlow<RoutingConfig> = _config.asStateFlow()
    override suspend fun refreshConfig() { delay(500); _config.value = RoutingConfig() }
    private val _forceCloud = MutableStateFlow(false)
    override val forceCloud: StateFlow<Boolean> = _forceCloud.asStateFlow()
    override fun setForceCloud(value: Boolean) { _forceCloud.value = value }

    /** Fake-only: simulate airplane mode. */
    fun setOnline(value: Boolean) {
        val was = _online.value
        _online.value = value
        if (value && !was) {
            scope.launch {
                delay(800)
                _inspections.update { l -> l.map { it.copy(synced = true) } }
                drain()
            }
        }
    }

    // Model
    private val _model = MutableStateFlow(ModelStatus(ModelState.CHECKING))
    override val model: StateFlow<ModelStatus> = _model.asStateFlow()
    override suspend fun checkModel() {
        _model.update { it.copy(state = ModelState.CHECKING, error = null) }
        delay(700)
        _model.update { if (it.state == ModelState.CHECKING) it.copy(state = ModelState.DOWNLOADABLE) else it }
    }
    override suspend fun downloadModel() {
        _model.value = ModelStatus(ModelState.DOWNLOADING, progress = 0f)
        for (i in 1..20) {
            delay(250)
            _model.value = ModelStatus(ModelState.DOWNLOADING, progress = i / 20f)
        }
        _model.value = ModelStatus(ModelState.AVAILABLE, baseModelName = FAKE_BASE_MODEL)
    }
    override suspend fun warmUpModel() {
        delay(1400)
        _model.update { it.copy(warmedUp = true) }
    }

    /** Fake-only: step through every model state so each Model-screen layout can be seen. */
    fun cycleModelState() {
        _model.value = when (_model.value.state) {
            ModelState.CHECKING -> ModelStatus(ModelState.UNAVAILABLE, error = "Device does not support the on-device model")
            ModelState.UNAVAILABLE -> ModelStatus(ModelState.DOWNLOADABLE)
            ModelState.DOWNLOADABLE -> ModelStatus(ModelState.DOWNLOADING, progress = 0.42f)
            ModelState.DOWNLOADING -> ModelStatus(ModelState.AVAILABLE, baseModelName = FAKE_BASE_MODEL)
            ModelState.AVAILABLE -> ModelStatus(ModelState.CHECKING)
        }
    }

    // Catalogue
    private val _skus = MutableStateFlow(
        listOf(
            Sku("sku-oat-cookies-200", "Sunrise Oat Cookies 200 g", "200 g", 90, REQUIRED),
            Sku("sku-millet-bar-40", "Sunrise Millet Bar 40 g", "40 g", 120, REQUIRED),
            Sku("sku-multigrain-400", "Sunrise Multigrain Bread 400 g", "400 g", 3, REQUIRED),
        ),
    )
    override val skus: StateFlow<List<Sku>> = _skus.asStateFlow()
    private val _batches = MutableStateFlow(
        listOf(
            Batch("B-OC-2611A", "sku-oat-cookies-200", "Line 1", "A", "open", 0, 0, 0),
            Batch("B-MB-2611A", "sku-millet-bar-40", "Line 2", "A", "open", 0, 0, 0),
            Batch("B-MG-2811B", "sku-multigrain-400", "Line 3", "B", "open", 0, 0, 0),
        ),
    )
    override val batches: StateFlow<List<Batch>> = _batches.asStateFlow()
    private val _selection = MutableStateFlow<InspectContext?>(null)
    override val selection: StateFlow<InspectContext?> = _selection.asStateFlow()
    override fun select(ctx: InspectContext) {
        _selection.value = ctx
        prefs.edit().putString("sel", listOf(ctx.batchId, ctx.skuId, ctx.line, ctx.shift).joinToString("|")).apply()
    }
    override fun batch(batchId: String): Flow<Batch?> = _batches.map { l -> l.firstOrNull { it.id == batchId } }

    // Inspections
    private val _inspections = MutableStateFlow<List<InspectionRecord>>(emptyList())
    override fun todayInspections(): Flow<List<InspectionRecord>> =
        _inspections.map { l -> l.sortedByDescending { it.clientCreatedAt } }
    override fun inspection(id: String): Flow<InspectionRecord?> = _inspections.map { l -> l.firstOrNull { it.id == id } }

    private var scanCounter = 0

    override suspend fun inspect(image: Bitmap, ctx: InspectContext, onStage: (InspectStage) -> Unit): InspectionRecord {
        onStage(InspectStage.PREPARING)
        delay(250)
        val sku = _skus.value.first { it.id == ctx.skuId }
        val isOnline = _online.value
        val localOk = _model.value.state == ModelState.AVAILABLE
        val idx = scanCounter++ % SCENARIOS
        val id = "insp-" + System.currentTimeMillis().toString(36) + "-" + idx
        val now = System.currentTimeMillis()
        val cfg = _config.value

        val record: InspectionRecord
        if (!localOk && !isOnline) {
            // No local model and no network: deferred cloud read (CONTRACT "No local model and offline").
            onStage(InspectStage.SAVING)
            delay(300)
            record = InspectionRecord(
                id, ctx.batchId, ctx.skuId, ctx.line, ctx.shift, null, emptyList(), Verdict.NEEDS_REVIEW, Severity.NONE,
                null, InferenceSource.NONE, "", 0, 0, Reason.NO_LOCAL_MODEL, true, null, null,
                SecondOpinion("queued", "NO_LOCAL_MODEL", true, now), now, false, null,
            )
        } else {
            val useLocal = localOk && !_forceCloud.value
            val t0 = System.nanoTime()
            if (useLocal) {
                onStage(InspectStage.RUNNING_ON_DEVICE)
                delay(650L + rnd.nextLong(250))
                if (idx == 3) { onStage(InspectStage.SCHEMA_RETRY); delay(450) }
            } else {
                onStage(InspectStage.RUNNING_IN_CLOUD)
                delay(1500L + rnd.nextLong(500))
            }
            val latency = (System.nanoTime() - t0) / 1_000_000
            onStage(InspectStage.VALIDATING)
            delay(200)
            val ex = scenario(idx, sku)
            val vr = Validator.validate(ex, sku, LocalDate.now())
            val source = if (useLocal) InferenceSource.ON_DEVICE else InferenceSource.IN_CLOUD
            val modelName = if (useLocal) _model.value.baseModelName.orEmpty() else cfg.cloudModelName
            val decision = RoutingPolicy.afterT1(source, ex.confidence, vr.severity, cfg)
            val so = if (decision.secondOpinion) SecondOpinion("queued", decision.reason!!.name, false, now) else null
            val reason = when {
                _forceCloud.value -> Reason.FORCED_CLOUD
                !localOk -> Reason.NO_LOCAL_MODEL
                else -> Reason.DEFAULT_LOCAL
            }
            onStage(InspectStage.SAVING)
            delay(250)
            record = InspectionRecord(
                id, ctx.batchId, ctx.skuId, ctx.line, ctx.shift, ex, vr.checks, vr.verdict, vr.severity, ex.confidence,
                source, modelName, latency, 420, reason, !isOnline, null, null, so, now, isOnline, null,
            )
        }
        _inspections.update { it + record }
        bumpBatch(ctx.batchId, record.verdict)
        if (isOnline && record.secondOpinion != null) scope.launch { delay(3000); drain() }
        return record
    }

    private fun bumpBatch(batchId: String, v: Verdict) = _batches.update { l ->
        l.map { b ->
            if (b.id != batchId) b else {
                val n = b.copy(
                    passCount = b.passCount + if (v == Verdict.PASS) 1 else 0,
                    failCount = b.failCount + if (v == Verdict.FAIL) 1 else 0,
                    reviewCount = b.reviewCount + if (v == Verdict.NEEDS_REVIEW) 1 else 0,
                )
                // Stand-in for the supervisor approving a CAPA report on the web console.
                if (n.failCount >= 3 && n.status == "open") n.copy(status = "hold") else n
            }
        }
    }

    override suspend fun addNote(inspectionId: String, note: String): RouterRun<DefectClass> {
        val rec = _inspections.value.firstOrNull { it.id == inspectionId } ?: throw IllegalArgumentException("Inspection not found")
        val local = _model.value.state == ModelState.AVAILABLE && !_forceCloud.value
        if (!local && !_online.value) throw OfflineException("No on-device model and no network. Note saved is not possible yet.")
        delay(if (local) 500 else 1100)
        val n = note.lowercase()
        val cls = when {
            "leak" in n || "seal" in n -> DefectClass.SEAL_LEAK
            "print" in n || "label" in n -> DefectClass.LABEL_MISPRINT
            "expiry" in n || "exp" in n || "date" in n -> DefectClass.EXPIRY_MISSING
            "under" in n || "weight" in n || "fill" in n -> DefectClass.UNDERFILL
            "hair" in n || "foreign" in n || "insect" in n || "plastic" in n -> DefectClass.FOREIGN_MATTER
            "tear" in n || "torn" in n || "dent" in n || "damage" in n -> DefectClass.PACK_DAMAGE
            else -> DefectClass.OTHER
        }
        _inspections.update { l -> l.map { if (it.id == rec.id) it.copy(note = note, defectClass = cls) else it } }
        return RouterRun(
            cls, if (local) InferenceSource.ON_DEVICE else InferenceSource.IN_CLOUD,
            if (local) _model.value.baseModelName.orEmpty() else _config.value.cloudLiteModelName,
            if (local) 480 else 1050, if (local) Mode.PREFER_ON_DEVICE else Mode.ONLY_IN_CLOUD,
            if (local) Reason.DEFAULT_LOCAL else Reason.NO_LOCAL_MODEL, 90,
        )
    }

    override suspend fun overrideDefectClass(inspectionId: String, cls: DefectClass) {
        _inspections.update { l -> l.map { if (it.id == inspectionId) it.copy(defectClass = cls) else it } }
    }

    override suspend fun explainHindi(inspectionId: String): RouterRun<String> {
        if (!_online.value) throw OfflineException()
        val rec = _inspections.value.firstOrNull { it.id == inspectionId } ?: throw IllegalArgumentException("Inspection not found")
        delay(1200)
        val failed = rec.checks.filter { !it.pass }
        val text = if (failed.isEmpty() && rec.verdict == Verdict.PASS) {
            "सभी जाँच सफल रहीं। यह पैक आगे भेजा जा सकता है।"
        } else {
            val reasons = failed.joinToString("\n") { "• " + (HINDI_REASON[it.id] ?: it.id) }
                .ifBlank { "• लेबल साफ़ नहीं पढ़ा जा सका।" }
            "इस पैक को रोका गया है क्योंकि:\n$reasons\n\nअगला कदम: पैक को अलग रखें, बैच कोड नोट करें और सुपरवाइज़र को बताएँ।"
        }
        return RouterRun(text, InferenceSource.IN_CLOUD, _config.value.cloudLiteModelName, 1180, Mode.ONLY_IN_CLOUD, Reason.POLICY, 210)
    }

    // Cloud job queue
    private val _pending = MutableStateFlow(0)
    override val pendingJobs: StateFlow<Int> = _pending.asStateFlow()
    private val _draining = MutableStateFlow(false)
    override val draining: StateFlow<Boolean> = _draining.asStateFlow()

    override suspend fun syncNow() {
        if (!_online.value) throw OfflineException()
        drain()
    }

    private suspend fun drain() {
        if (!_online.value) return
        drainLock.withLock {
            _draining.value = true
            try {
                while (_online.value) {
                    val next = _inspections.value.firstOrNull { it.secondOpinion?.status == "queued" } ?: break
                    patchSo(next.id) { it.copy(status = "running") }
                    delay(1800)
                    if (!_online.value) { patchSo(next.id) { it.copy(status = "queued") }; break }
                    val done = completeSecondOpinion(next)
                    _inspections.update { l -> l.map { if (it.id == next.id) done else it } }
                }
            } finally {
                _draining.value = false
            }
        }
    }

    private fun patchSo(id: String, f: (SecondOpinion) -> SecondOpinion) =
        _inspections.update { l -> l.map { if (it.id == id && it.secondOpinion != null) it.copy(secondOpinion = f(it.secondOpinion)) else it } }

    private fun completeSecondOpinion(rec: InspectionRecord): InspectionRecord {
        val so = rec.secondOpinion!!
        val sku = _skus.value.first { it.id == rec.skuId }
        val dev = rec.extracted
        val cloudEx = when (so.reason) {
            "LOW_CONFIDENCE" -> dev!!.copy(
                expDate = LocalDate.now().plusDays(sku.minShelfLifeDays + 200L).toString(),
                vegMark = VegMark.PRESENT, legibility = Legibility.GOOD, confidence = 0.94,
            )
            "NO_LOCAL_MODEL" -> scenario(0, sku).copy(confidence = 0.9)
            else -> dev!!.copy(confidence = 0.95)
        }
        val vr = Validator.validate(cloudEx, sku, LocalDate.now())
        val diffs = if (dev == null || so.reason == "NO_LOCAL_MODEL") emptyList() else diff(dev, cloudEx)
        val rec2 = when (vr.verdict) { Verdict.FAIL -> "HOLD_PACK"; Verdict.NEEDS_REVIEW -> "REINSPECT"; Verdict.PASS -> "ACCEPT" }
        val reasonText = when {
            so.reason == "NO_LOCAL_MODEL" -> "Deferred cloud read: no on-device model was available offline."
            diffs.isEmpty() -> "Cloud reading matches the device reading."
            else -> "Cloud read ${diffs.size} field(s) differently from the device."
        }
        val finished = so.copy(
            status = "done", imageSent = so.imageSent || so.reason == "NO_LOCAL_MODEL",
            result = SecondOpinionResult(cloudEx, so.reason != "NO_LOCAL_MODEL" && diffs.isEmpty(), diffs, rec2, reasonText),
            checks = vr.checks, verdict = vr.verdict, severity = vr.severity, model = _config.value.cloudModelName,
            latencyMs = 1800, completedAt = System.currentTimeMillis(),
        )
        return rec.copy(secondOpinion = finished)
    }

    private fun diff(d: Extracted, c: Extracted): List<Disagreement> {
        fun cmp(name: String, a: Any?, b: Any?) = if (a != b) Disagreement(name, a?.toString(), b?.toString()) else null
        return listOfNotNull(
            cmp("batchCode", d.batchCode, c.batchCode), cmp("mfgDate", d.mfgDate, c.mfgDate), cmp("expDate", d.expDate, c.expDate),
            cmp("mrp", d.mrp, c.mrp), cmp("fssaiLicence", d.fssaiLicence, c.fssaiLicence), cmp("netQty", d.netQty, c.netQty),
            cmp("vegMark", d.vegMark, c.vegMark), cmp("seal", d.seal, c.seal), cmp("legibility", d.legibility, c.legibility),
        )
    }

    // Evaluation (simulated)
    override suspend fun runEval(forceCloud: Boolean, onProgress: (done: Int, total: Int) -> Unit): List<EvalRow> {
        val localOk = _model.value.state == ModelState.AVAILABLE
        if ((forceCloud || !localOk) && !_online.value) throw OfflineException("Cloud evaluation needs a network connection.")
        val onDevice = !forceCloud && localOk
        val rows = mutableListOf<EvalRow>()
        val total = EVAL.size
        onProgress(0, total)
        EVAL.forEachIndexed { i, (file, sku, expected, failed) ->
            delay(if (onDevice) 260 else 420)
            val miss = i == 4 || (!onDevice && i == 8)
            val verdict = if (miss) Verdict.NEEDS_REVIEW else expected
            val fieldsOk = if (miss) 6 else if (i % 5 == 3) 7 else 8
            rows += EvalRow(
                file, sku, expected, failed, verdict, if (miss) emptyList() else listOfNotNull(failed), fieldsOk, 8,
                if (onDevice) InferenceSource.ON_DEVICE else InferenceSource.IN_CLOUD,
                if (onDevice) _model.value.baseModelName.orEmpty() else _config.value.cloudModelName,
                if (onDevice) 700L + rnd.nextLong(500) else 1300L + rnd.nextLong(1400), null,
            )
            onProgress(i + 1, total)
        }
        return rows
    }

    init {
        scope.launch {
            _inspections.collect { l -> _pending.value = l.count { it.secondOpinion?.status.let { s -> s == "queued" || s == "running" } } }
        }
        scope.launch {
            delay(500)
            prefs.getString("auth", null)?.split("|")?.takeIf { it.size == 6 }?.let {
                _authUser.value = AuthUser(it[0], it[1].toBoolean(), it[2].ifEmpty { null }, it[3].ifEmpty { null }, it[4].ifEmpty { null }, it[5].split(",").filter(String::isNotEmpty))
            }
            if (_authUser.value != null && prefs.getBoolean("joined", false)) _session.value = Session("fake-uid", "demo-plant", "inspector")
            prefs.getString("sel", null)?.split("|")?.takeIf { it.size == 4 }?.let {
                _selection.value = InspectContext(it[0], it[1], it[2], it[3])
            }
            _sessionLoading.value = false
            checkModel()
        }
    }

    private fun scenario(idx: Int, sku: Sku): Extracted {
        val today = LocalDate.now()
        val base = Extracted(
            batchCode = "FK" + (2200 + idx), mfgDate = today.minusDays(2).toString(),
            expDate = today.plusDays(sku.minShelfLifeDays + 150L).toString(), mrp = "Rs 45.00",
            fssaiLicence = "11815908301661", netQty = sku.netQty, vegMark = VegMark.PRESENT, seal = Seal.INTACT,
            legibility = Legibility.GOOD, confidence = 0.93,
        )
        return when (idx % SCENARIOS) {
            1 -> base.copy(netQty = "180 g", confidence = 0.9)
            2 -> base.copy(seal = Seal.DAMAGED, confidence = 0.91)
            3 -> base.copy(expDate = null, vegMark = VegMark.UNCLEAR, legibility = Legibility.POOR, confidence = 0.55)
            5 -> base.copy(expDate = null, confidence = 0.88)
            else -> base
        }
    }

    companion object {
        const val FAKE_BASE_MODEL = "fake-nano-demo (synthetic)"
        private const val SCENARIOS = 6
        private val REQUIRED = listOf("batchCode", "mfgDate", "expDate", "mrp", "fssaiLicence", "netQty", "vegMark")
        private val HINDI_REASON = mapOf(
            "batch_present" to "बैच कोड नहीं मिला",
            "mfg_present" to "निर्माण तिथि नहीं मिली",
            "exp_present" to "समाप्ति तिथि (EXP) लेबल पर नहीं मिली",
            "exp_after_mfg" to "समाप्ति तिथि निर्माण तिथि से पहले है",
            "not_expired" to "पैक की समाप्ति तिथि निकल चुकी है",
            "shelf_life" to "शेष शेल्फ़ लाइफ़ न्यूनतम सीमा से कम है",
            "fssai_format" to "FSSAI लाइसेंस नंबर सही नहीं है",
            "mrp_present" to "MRP नहीं मिला",
            "net_qty_match" to "शुद्ध मात्रा SKU से मेल नहीं खाती",
            "veg_mark" to "शाकाहारी चिह्न स्पष्ट नहीं है",
            "seal_intact" to "पैक की सील क्षतिग्रस्त है",
            "legible" to "लेबल साफ़ पढ़ने योग्य नहीं है",
        )
        private data class E(val file: String, val sku: String, val expected: Verdict, val failedCheck: String?)
        private val EVAL = listOf(
            E("label_01.png", "sku-millet-bar-40", Verdict.PASS, null),
            E("label_02.png", "sku-multigrain-400", Verdict.PASS, null),
            E("label_03.png", "sku-oat-cookies-200", Verdict.FAIL, "exp_present"),
            E("label_04.png", "sku-oat-cookies-200", Verdict.FAIL, "net_qty_match"),
            E("label_05.png", "sku-millet-bar-40", Verdict.FAIL, "seal_intact"),
            E("label_06.png", "sku-multigrain-400", Verdict.PASS, null),
            E("label_07.png", "sku-millet-bar-40", Verdict.FAIL, "fssai_format"),
            E("label_08.png", "sku-oat-cookies-200", Verdict.PASS, null),
            E("label_09.png", "sku-multigrain-400", Verdict.FAIL, "not_expired"),
            E("label_10.png", "sku-oat-cookies-200", Verdict.NEEDS_REVIEW, "veg_mark"),
        )
    }
}
