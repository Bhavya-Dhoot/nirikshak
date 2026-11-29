package app.nirikshak.data

import android.util.Log
import app.nirikshak.ai.CallEnv
import app.nirikshak.ai.HybridRouter
import app.nirikshak.ai.QuotaException
import app.nirikshak.ai.quotaRetryMs
import app.nirikshak.domain.Check
import app.nirikshak.domain.Reason
import app.nirikshak.domain.Sku
import app.nirikshak.domain.Validator
import app.nirikshak.domain.Verdict
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Drains cloudJobs while the process is in the foreground and online. Order: secondOpinion, then capa, oldest first,
 * one at a time. Each job is claimed with a transaction (CONTRACT.md) so the phone and the web console never both run it.
 */
class CloudJobQueue(
    private val repo: FirestoreRepo,
    private val router: HybridRouter,
    private val images: ImageStore,
    private val scope: CoroutineScope,
    private val session: () -> Session?,
    private val env: () -> CallEnv,
    private val isForeground: () -> Boolean,
    private val findSku: suspend (Session, String) -> Sku?,
) {
    private val mutex = Mutex()
    private val _pending = MutableStateFlow(0)
    val pendingJobs: StateFlow<Int> = _pending.asStateFlow()
    private val _draining = MutableStateFlow(false)
    val draining: StateFlow<Boolean> = _draining.asStateFlow()
    @Volatile private var rows: List<JobRow> = emptyList()
    private val json = Json { encodeDefaults = true }

    /** Collect the live job list; kicks a drain when a new queued job has reached the server. */
    suspend fun collectJobs(flow: Flow<List<JobRow>>) {
        flow.collect { list ->
            rows = list
            val s = session()
            _pending.value = if (s == null) 0 else list.count { relevant(s, it) && !exhausted(it) }
            if (s != null && list.any { relevant(s, it) && it.status == "queued" && !it.pendingWrite }) requestDrain()
        }
    }

    fun requestDrain() {
        if (mutex.isLocked) return
        scope.launch { drain() }
    }

    suspend fun drain() {
        if (!mutex.tryLock()) return
        try {
            _draining.value = true
            val attempted = mutableSetOf<String>()
            while (true) {
                val s = session() ?: break
                val e = env()
                if (!e.online || !isForeground()) break
                val next = candidates(s).firstOrNull { it.id !in attempted } ?: break
                attempted += next.id
                val quotaMs = processOne(s, next)
                if (quotaMs != null) {
                    // Free-tier 429: the job went back to queued; wait out Google's delay, then try it again.
                    attempted -= next.id
                    delay(quotaMs)
                }
            }
        } finally {
            _draining.value = false
            mutex.unlock()
        }
    }

    private fun relevant(s: Session, r: JobRow) = when (r.type) {
        "secondOpinion" -> r.createdBy == s.uid
        "capa" -> true
        else -> false // digest jobs are the web console's
    }

    private fun exhausted(r: JobRow) = r.status == "error" && r.attempts >= FirestoreRepo.MAX_ATTEMPTS

    private fun candidates(s: Session): List<JobRow> =
        rows.filter { relevant(s, it) && !it.pendingWrite && !exhausted(it) }
            .sortedWith(compareBy<JobRow>({ if (it.type == "secondOpinion") 0 else 1 }, { it.clientCreatedAt }))

    /** Returns the quota retry delay (ms) when the job hit a 429 and was released, else null. */
    private suspend fun processOne(s: Session, row: JobRow): Long? {
        val claimed = try { repo.claimJob(s, row.id) } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Log.w(TAG, "claim ${row.id} failed: ${e.message}")
            return null
        } ?: return null
        try {
            when (claimed.type) {
                "secondOpinion" -> runSecondOpinion(s, claimed)
                "capa" -> runCapa(s, claimed)
                else -> repo.finishJob(s, claimed.id, null, "unsupported job type ${claimed.type}")
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { runCatching { repo.finishJob(s, claimed.id, null, "cancelled") } }
            throw e
        } catch (e: Exception) {
            val quotaMs = quotaRetryMs(e)
            if (quotaMs != null) {
                Log.w(TAG, "job ${claimed.id} hit the cloud quota, released for ${quotaMs} ms")
                runCatching { repo.releaseJob(s, claimed.id) }
                return quotaMs
            }
            Log.w(TAG, "job ${claimed.id} failed: ${e.message}")
            runCatching { repo.finishJob(s, claimed.id, null, e.message ?: e.javaClass.simpleName) }
            if (claimed.type == "secondOpinion" && claimed.attempts >= FirestoreRepo.MAX_ATTEMPTS) {
                runCatching { markSecondOpinionFailed(s, claimed, e.message ?: "failed") }
            }
        }
        return null
    }

    private suspend fun markSecondOpinionFailed(s: Session, job: ClaimedJob, error: String) {
        val rec = repo.getInspection(s, job.refId) ?: return
        val prev = rec.secondOpinion
        repo.writeSecondOpinion(
            s, rec.id,
            SecondOpinion("error", prev?.reason ?: job.reason, prev?.imageSent ?: false, prev?.queuedAt ?: rec.clientCreatedAt, error = error.take(200)),
        )
    }

    // ---- T3 second opinion / deferred cloud read

    private suspend fun runSecondOpinion(s: Session, job: ClaimedJob) {
        val rec = repo.getInspection(s, job.refId) ?: error("inspection ${job.refId} not found")
        val sku = findSku(s, rec.skuId) ?: error("sku ${rec.skuId} not found")
        val prev = rec.secondOpinion
        val reason = prev?.reason ?: job.reason
        val queuedAt = prev?.queuedAt ?: rec.clientCreatedAt
        val deferred = rec.extracted == null
        val base = env()
        val callEnv = base.copy(refId = rec.id)
        val sendImage = deferred || base.cfg.secondOpinionSendImage
        val bitmap = if (sendImage) images.load(rec.id) else null
        if (deferred && bitmap == null) error("photo is not available on this device")
        val date: LocalDate = Instant.ofEpochMilli(rec.clientCreatedAt).atZone(ZoneId.systemDefault()).toLocalDate()

        val so = if (deferred) {
            val o = router.extractT1(bitmap!!, sku, callEnv, cloudOnlyReason = Reason.NO_LOCAL_MODEL)
            o.quotaRetryMs?.let { throw QuotaException(it) }
            val ex = o.extracted ?: error("cloud read did not produce a valid extraction")
            val v = Validator.validate(ex, sku, date)
            SecondOpinion(
                status = "done", reason = reason, imageSent = true, queuedAt = queuedAt,
                result = SecondOpinionResult(
                    extracted = ex, agreesWithDevice = false, disagreements = emptyList(),
                    recommendation = recommendationFor(v.verdict),
                    reason = if (reason == "NO_LOCAL_MODEL") DEFERRED_REASON_NO_MODEL else DEFERRED_REASON_OTHER,
                ),
                checks = v.checks, verdict = v.verdict, severity = v.severity,
                model = o.model, latencyMs = o.latencyMs, completedAt = System.currentTimeMillis(),
            )
        } else {
            val ex = rec.extracted!!
            val failed = rec.checks.filter { !it.pass }
            val run = router.secondOpinion(
                skuJson = json.encodeToString(Sku.serializer(), sku),
                extractedJson = json.encodeToString(app.nirikshak.domain.Extracted.serializer(), ex),
                checksJson = json.encodeToString(ListSerializer(Check.serializer()), failed),
                image = bitmap, env = callEnv,
            )
            val t3 = run.data
            val v = Validator.validate(t3.extracted, sku, date)
            SecondOpinion(
                status = "done", reason = reason, imageSent = run.imageSentToCloud, queuedAt = queuedAt,
                result = SecondOpinionResult(t3.extracted, t3.agreesWithDevice, t3.disagreements, t3.recommendation, t3.reason),
                checks = v.checks, verdict = v.verdict, severity = v.severity,
                model = run.model, latencyMs = run.latencyMs, completedAt = System.currentTimeMillis(),
            )
        }
        repo.writeSecondOpinion(s, rec.id, so)
        // A deferred read resolves a pack that was counted as REVIEW: move the batch count to the cloud verdict so a
        // cluster of failures found after an offline shift still triggers a CAPA. The device's own verdict is unchanged.
        // Same condition as resolvedVerdict(); the stored record still has the pre-job secondOpinion, so test the new one.
        val resolved = rec.copy(secondOpinion = so).cloudResolvedVerdict()
        if (deferred && resolved != null) {
            repo.moveBatchCount(s, rec.batchId, from = Verdict.NEEDS_REVIEW, to = resolved)
            if (resolved == Verdict.FAIL) repo.queueCapaIfNeeded(s, rec.batchId, base.cfg.capaTriggerFailCount)
        }
        repo.finishJob(s, job.id, rec.id, null)
    }

    // ---- T4 CAPA

    private suspend fun runCapa(s: Session, job: ClaimedJob) {
        val batch = repo.getBatch(s, job.refId) ?: error("batch ${job.refId} not found")
        val inspections = repo.inspectionsForBatch(s, batch.id)
        if (inspections.isEmpty()) error("no inspections for batch ${batch.id}")
        val batchJson = buildJsonObject {
            put("id", batch.id); put("skuId", batch.skuId); put("line", batch.line); put("shift", batch.shift)
            put("status", batch.status); put("passCount", batch.passCount); put("failCount", batch.failCount)
            put("reviewCount", batch.reviewCount)
        }.toString()
        val inspectionsJson = buildJsonArray {
            inspections.forEach { r ->
                add(buildJsonObject {
                    put("id", r.id)
                    put("time", Instant.ofEpochMilli(r.clientCreatedAt).toString())
                    put("verdict", resolvedVerdict(r).name)
                    put("failedChecks", buildJsonArray { resolvedFailedChecks(r).forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                    put("defectClass", r.defectClass?.name)
                    put("note", r.note)
                })
            }
        }.toString()
        val run = router.capa(batchJson, inspectionsJson, env().copy(refId = batch.id))
        val capaId = repo.createCapa(s, batch.id, run.data, run.model, run.latencyMs, inspections.map { it.id })
        repo.finishJob(s, job.id, capaId, null)
    }

    companion object {
        private const val TAG = "CloudJobQueue"
        const val DEFERRED_REASON_NO_MODEL = "Deferred cloud read: no on-device model was available offline."
        const val DEFERRED_REASON_OTHER = "Deferred cloud read: the on-device reading was unavailable."

        /** FAIL -> HOLD_PACK, NEEDS_REVIEW -> REINSPECT, PASS -> ACCEPT (CONTRACT.md). */
        fun recommendationFor(v: Verdict): String = when (v) {
            Verdict.FAIL -> "HOLD_PACK"
            Verdict.NEEDS_REVIEW -> "REINSPECT"
            Verdict.PASS -> "ACCEPT"
        }
    }
}
