package app.nirikshak.data

import android.util.Log
import app.nirikshak.ai.RoutingEvent
import app.nirikshak.domain.Check
import app.nirikshak.domain.CheckSeverity
import app.nirikshak.domain.DefectClass
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Legibility
import app.nirikshak.domain.Reason
import app.nirikshak.domain.Seal
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Sku
import app.nirikshak.domain.VegMark
import app.nirikshak.domain.Verdict
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

// ------------------------------------------------------------------ codecs (Firestore maps <-> contract types)

private fun str(v: Any?): String? = v as? String
private fun num(v: Any?): Number? = v as? Number

@Suppress("UNCHECKED_CAST")
private fun map(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>

private inline fun <reified E : Enum<E>> enumOr(v: Any?, default: E): E =
    enumValues<E>().firstOrNull { it.name == v } ?: default

internal fun extractedToMap(e: Extracted): Map<String, Any?> = mapOf(
    "batchCode" to e.batchCode, "mfgDate" to e.mfgDate, "expDate" to e.expDate, "mrp" to e.mrp,
    "fssaiLicence" to e.fssaiLicence, "netQty" to e.netQty,
    "vegMark" to e.vegMark.name, "seal" to e.seal.name, "legibility" to e.legibility.name, "confidence" to e.confidence,
)

internal fun mapToExtracted(m: Map<String, Any?>?): Extracted? {
    m ?: return null
    return Extracted(
        batchCode = str(m["batchCode"]), mfgDate = str(m["mfgDate"]), expDate = str(m["expDate"]), mrp = str(m["mrp"]),
        fssaiLicence = str(m["fssaiLicence"]), netQty = str(m["netQty"]),
        vegMark = enumOr(m["vegMark"], VegMark.UNCLEAR), seal = enumOr(m["seal"], Seal.UNCLEAR),
        legibility = enumOr(m["legibility"], Legibility.POOR),
        confidence = num(m["confidence"])?.toDouble() ?: 0.0,
    )
}

internal fun checksToList(c: List<Check>): List<Map<String, Any?>> =
    c.map { mapOf("id" to it.id, "pass" to it.pass, "evidence" to it.evidence, "severity" to it.severity?.name) }

internal fun listToChecks(v: Any?): List<Check> = (v as? List<*>).orEmpty().mapNotNull { e ->
    val m = map(e) ?: return@mapNotNull null
    Check(
        id = str(m["id"]) ?: return@mapNotNull null,
        pass = m["pass"] as? Boolean ?: false,
        evidence = str(m["evidence"]) ?: "",
        severity = (m["severity"] as? String)?.let { s -> CheckSeverity.entries.firstOrNull { it.name == s } },
    )
}

internal fun secondOpinionToMap(s: SecondOpinion): Map<String, Any?> {
    val m = mutableMapOf<String, Any?>(
        "status" to s.status, "reason" to s.reason, "imageSent" to s.imageSent, "queuedAt" to s.queuedAt,
    )
    s.result?.let { r ->
        m["result"] = mapOf(
            "extracted" to extractedToMap(r.extracted), "agreesWithDevice" to r.agreesWithDevice,
            "disagreements" to r.disagreements.map { mapOf("field" to it.field, "deviceValue" to it.deviceValue, "yourValue" to it.yourValue) },
            "recommendation" to r.recommendation, "reason" to r.reason,
        )
    }
    s.checks?.let { m["checks"] = checksToList(it) }
    s.verdict?.let { m["verdict"] = it.name }
    s.severity?.let { m["severity"] = it.name }
    s.model?.let { m["model"] = it }
    s.latencyMs?.let { m["latencyMs"] = it }
    s.completedAt?.let { m["completedAt"] = it }
    s.error?.let { m["error"] = it }
    return m
}

internal fun mapToSecondOpinion(m: Map<String, Any?>?): SecondOpinion? {
    m ?: return null
    val r = map(m["result"])?.let { rm ->
        SecondOpinionResult(
            extracted = mapToExtracted(map(rm["extracted"])) ?: return@let null,
            agreesWithDevice = rm["agreesWithDevice"] as? Boolean ?: false,
            disagreements = (rm["disagreements"] as? List<*>).orEmpty().mapNotNull { d ->
                val dm = map(d) ?: return@mapNotNull null
                Disagreement(str(dm["field"]) ?: return@mapNotNull null, str(dm["deviceValue"]), str(dm["yourValue"]))
            },
            recommendation = str(rm["recommendation"]) ?: "REINSPECT",
            reason = str(rm["reason"]) ?: "",
        )
    }
    return SecondOpinion(
        status = str(m["status"]) ?: "queued", reason = str(m["reason"]) ?: "", imageSent = m["imageSent"] as? Boolean ?: false,
        queuedAt = num(m["queuedAt"])?.toLong() ?: 0L, result = r,
        checks = if (m["checks"] != null) listToChecks(m["checks"]) else null,
        verdict = (m["verdict"] as? String)?.let { v -> Verdict.entries.firstOrNull { it.name == v } },
        severity = (m["severity"] as? String)?.let { v -> Severity.entries.firstOrNull { it.name == v } },
        model = str(m["model"]), latencyMs = num(m["latencyMs"])?.toLong(), completedAt = num(m["completedAt"])?.toLong(),
        error = str(m["error"]),
    )
}

internal fun DocumentSnapshot.toRecord(imagePath: (String) -> String?): InspectionRecord? {
    if (!exists()) return null
    val d = data ?: return null
    return InspectionRecord(
        id = id, batchId = str(d["batchId"]) ?: "", skuId = str(d["skuId"]) ?: "", line = str(d["line"]) ?: "",
        shift = str(d["shift"]) ?: "",
        extracted = mapToExtracted(map(d["extracted"])), checks = listToChecks(d["checks"]),
        verdict = enumOr(d["verdict"], Verdict.NEEDS_REVIEW), severity = enumOr(d["severity"], Severity.NONE),
        confidence = num(d["confidence"])?.toDouble(),
        inferenceSource = enumOr(d["inferenceSource"], InferenceSource.NONE), model = str(d["model"]) ?: "",
        latencyMs = num(d["latencyMs"])?.toLong() ?: 0L, tokensEst = num(d["tokensEst"])?.toInt() ?: 0,
        routingReason = enumOr(d["routingReason"], Reason.DEFAULT_LOCAL), createdOffline = d["createdOffline"] as? Boolean ?: false,
        defectClass = (d["defectClass"] as? String)?.let { v -> DefectClass.entries.firstOrNull { it.name == v } },
        note = str(d["note"]), secondOpinion = mapToSecondOpinion(map(d["secondOpinion"])),
        clientCreatedAt = num(d["clientCreatedAt"])?.toLong() ?: 0L,
        synced = !metadata.hasPendingWrites(),
        localImagePath = imagePath(id),
    )
}

internal fun DocumentSnapshot.toBatch(): Batch? {
    if (!exists()) return null
    return Batch(
        id = id, skuId = getString("skuId") ?: "", line = getString("line") ?: "", shift = getString("shift") ?: "",
        status = getString("status") ?: "open",
        passCount = getLong("passCount")?.toInt() ?: 0, failCount = getLong("failCount")?.toInt() ?: 0,
        reviewCount = getLong("reviewCount")?.toInt() ?: 0,
    )
}

internal fun DocumentSnapshot.toSku(): Sku? {
    if (!exists()) return null
    return Sku(
        id = id, name = getString("name") ?: id, netQty = getString("netQty") ?: "",
        minShelfLifeDays = getLong("minShelfLifeDays")?.toInt() ?: 0,
        requiredFields = (get("requiredFields") as? List<*>).orEmpty().filterIsInstance<String>(),
    )
}

internal fun JsonElement.toAny(): Any? = when (this) {
    is JsonNull -> null
    is JsonObject -> mapValues { it.value.toAny() }
    is JsonArray -> map { it.toAny() }
    is JsonPrimitive -> if (isString) content else booleanOrNull ?: longOrNull ?: doubleOrNull ?: content
}

// ------------------------------------------------------------------ repository

data class JobSpec(val type: String, val refId: String, val reason: String) {
    val id: String get() = (if (type == "secondOpinion") "so_" else if (type == "capa") "capa_" else "${type}_") + refId
}

data class ClaimedJob(val id: String, val type: String, val refId: String, val createdBy: String, val attempts: Int, val reason: String)

data class JobRow(
    val id: String, val type: String, val refId: String, val status: String, val attempts: Int,
    val createdBy: String, val clientCreatedAt: Long, val pendingWrite: Boolean,
)

class FirestoreRepo(private val db: FirebaseFirestore, private val images: ImageStore) {
    private fun org(s: Session) = db.collection("orgs").document(s.orgId)
    private fun now() = System.currentTimeMillis()

    fun newInspectionId(s: Session): String = org(s).collection("inspections").document().id

    // ---- reads as flows

    private fun <T> Query.snapshots(mapper: (QuerySnapshot) -> T): Flow<T> = callbackFlow {
        val reg = addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (snap != null) trySend(mapper(snap)) else if (err != null) Log.w(TAG, "listener: ${err.message}")
        }
        awaitClose { reg.remove() }
    }

    fun skus(s: Session): Flow<List<Sku>> =
        org(s).collection("skus").snapshots { q -> q.documents.mapNotNull { it.toSku() }.sortedBy { it.name } }

    fun batches(s: Session): Flow<List<Batch>> =
        org(s).collection("batches").snapshots { q -> q.documents.mapNotNull { it.toBatch() }.sortedBy { it.id } }

    fun batch(s: Session, id: String): Flow<Batch?> = callbackFlow {
        val reg = org(s).collection("batches").document(id).addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (snap != null) trySend(snap.toBatch()) else if (err != null) Log.w(TAG, "batch listener: ${err.message}")
        }
        awaitClose { reg.remove() }
    }

    fun todayInspections(s: Session, startOfDayMs: Long): Flow<List<InspectionRecord>> =
        org(s).collection("inspections")
            .whereGreaterThanOrEqualTo("clientCreatedAt", startOfDayMs)
            .orderBy("clientCreatedAt", Query.Direction.DESCENDING)
            .snapshots { q -> q.documents.mapNotNull { it.toRecord(images::pathFor) } }

    fun inspection(s: Session, id: String): Flow<InspectionRecord?> = callbackFlow {
        val reg = org(s).collection("inspections").document(id).addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
            if (snap != null) trySend(snap.toRecord(images::pathFor)) else if (err != null) Log.w(TAG, "inspection listener: ${err.message}")
        }
        awaitClose { reg.remove() }
    }

    fun jobs(s: Session): Flow<List<JobRow>> =
        org(s).collection("cloudJobs").whereIn("status", listOf("queued", "running", "error")).snapshots { q ->
            q.documents.map { d ->
                JobRow(
                    id = d.id, type = d.getString("type") ?: "", refId = d.getString("refId") ?: "",
                    status = d.getString("status") ?: "", attempts = d.getLong("attempts")?.toInt() ?: 0,
                    createdBy = d.getString("createdBy") ?: "", clientCreatedAt = d.getLong("clientCreatedAt") ?: 0L,
                    pendingWrite = d.metadata.hasPendingWrites(),
                )
            }
        }

    // ---- one-shot reads

    suspend fun getInspection(s: Session, id: String): InspectionRecord? =
        org(s).collection("inspections").document(id).get().await().toRecord(images::pathFor)

    suspend fun getBatch(s: Session, id: String, source: Source = Source.DEFAULT): Batch? =
        org(s).collection("batches").document(id).get(source).await().toBatch()

    suspend fun getSku(s: Session, id: String): Sku? =
        org(s).collection("skus").document(id).get().await().toSku()

    /** Equality filter only (no composite index); newest 200 by clientCreatedAt, returned oldest first. */
    suspend fun inspectionsForBatch(s: Session, batchId: String): List<InspectionRecord> =
        org(s).collection("inspections").whereEqualTo("batchId", batchId).get().await().documents
            .mapNotNull { it.toRecord(images::pathFor) }.sortedBy { it.clientCreatedAt }.takeLast(200)

    // ---- writes (never awaited: offline they complete only when the server acks)

    private fun logFailure(what: String) = com.google.android.gms.tasks.OnFailureListener { Log.w(TAG, "$what failed: ${it.message}") }

    /** One batched write: inspection + batch counter (+ updatedAt) + optional so_ job. */
    fun writeInspection(s: Session, rec: InspectionRecord, promptVersion: String, job: JobSpec?) {
        val verdictField = when (rec.verdict) {
            Verdict.PASS -> "passCount"; Verdict.FAIL -> "failCount"; Verdict.NEEDS_REVIEW -> "reviewCount"
        }
        val doc = mapOf(
            "batchId" to rec.batchId, "skuId" to rec.skuId, "line" to rec.line, "shift" to rec.shift,
            "platform" to "android", "inspectorUid" to s.uid,
            "extracted" to rec.extracted?.let(::extractedToMap), "checks" to checksToList(rec.checks),
            "verdict" to rec.verdict.name, "severity" to rec.severity.name, "confidence" to rec.confidence,
            "inferenceSource" to rec.inferenceSource.name, "model" to rec.model, "latencyMs" to rec.latencyMs,
            "tokensEst" to rec.tokensEst, "promptVersion" to promptVersion, "routingReason" to rec.routingReason.name,
            "createdOffline" to rec.createdOffline, "defectClass" to rec.defectClass?.name, "note" to rec.note,
            "secondOpinion" to rec.secondOpinion?.let(::secondOpinionToMap),
            "createdAt" to FieldValue.serverTimestamp(), "clientCreatedAt" to rec.clientCreatedAt,
        )
        val b = db.batch()
        b.set(org(s).collection("inspections").document(rec.id), doc)
        b.update(
            org(s).collection("batches").document(rec.batchId),
            mapOf(verdictField to FieldValue.increment(1), "updatedAt" to FieldValue.serverTimestamp()),
        )
        job?.let { b.set(org(s).collection("cloudJobs").document(it.id), jobDoc(s, it)) }
        b.commit().addOnFailureListener(logFailure("inspection batch write"))
    }

    private fun jobDoc(s: Session, j: JobSpec): Map<String, Any?> = mapOf(
        "type" to j.type, "refId" to j.refId, "status" to "queued", "attempts" to 0, "claimedBy" to null,
        "createdBy" to s.uid, "platform" to "android", "reason" to j.reason, "resultId" to null, "error" to null,
        "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(), "clientCreatedAt" to now(),
    )

    /** Moves one count between verdict counters on a batch (counters are the only batch fields inspectors may change). */
    fun moveBatchCount(s: Session, batchId: String, from: Verdict, to: Verdict) {
        fun field(v: Verdict) = when (v) { Verdict.PASS -> "passCount"; Verdict.FAIL -> "failCount"; Verdict.NEEDS_REVIEW -> "reviewCount" }
        org(s).collection("batches").document(batchId).update(
            mapOf(field(from) to FieldValue.increment(-1), field(to) to FieldValue.increment(1), "updatedAt" to FieldValue.serverTimestamp()),
        ).addOnFailureListener(logFailure("batch count move"))
    }

    /**
     * After a FAIL: when failCount >= threshold and no capa_{batchId} job is known, queue one. Reads the local cache, which
     * already includes our own pending counter increment, so it never waits for the network.
     */
    suspend fun queueCapaIfNeeded(s: Session, batchId: String, threshold: Int) {
        try {
            val failCount = getBatch(s, batchId, Source.CACHE)?.failCount ?: return
            val ref = org(s).collection("cloudJobs").document("capa_$batchId")
            val exists = try { ref.get(Source.CACHE).await().exists() } catch (_: Exception) { false }
            if (app.nirikshak.ai.RoutingPolicy.shouldQueueCapa(failCount, threshold, exists)) {
                ref.set(jobDoc(s, JobSpec("capa", batchId, "FAIL_THRESHOLD"))).addOnFailureListener(logFailure("capa job"))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "capa check skipped: ${e.message}")
        }
    }

    fun setNote(s: Session, id: String, note: String, cls: DefectClass?) {
        val m = mutableMapOf<String, Any?>("note" to note, "updatedAt" to FieldValue.serverTimestamp())
        if (cls != null) m["defectClass"] = cls.name
        org(s).collection("inspections").document(id).update(m).addOnFailureListener(logFailure("note"))
    }

    fun setDefectClass(s: Session, id: String, cls: DefectClass) {
        org(s).collection("inspections").document(id)
            .update(mapOf("defectClass" to cls.name, "updatedAt" to FieldValue.serverTimestamp()))
            .addOnFailureListener(logFailure("defect class"))
    }

    fun logEvent(s: Session, e: RoutingEvent, online: Boolean = e.online) {
        val m = mapOf(
            "task" to e.task.name, "modeRequested" to e.modeRequested.name, "inferenceSource" to e.inferenceSource.name,
            "reason" to e.reason.name, "latencyMs" to e.latencyMs, "tokensEst" to e.tokensEst, "model" to e.model,
            "online" to online, "platform" to "android", "bytesToCloud" to e.bytesToCloud,
            "imageSentToCloud" to e.imageSentToCloud, "refId" to e.refId, "uid" to s.uid,
            "createdAt" to FieldValue.serverTimestamp(), "clientCreatedAt" to now(),
        )
        org(s).collection("routingEvents").add(m).addOnFailureListener(logFailure("routing event"))
    }

    /** Connectivity record written when the device comes back online (not an AI call). */
    fun logOfflinePeriod(s: Session, offlineMs: Long) {
        val m = mapOf(
            "task" to "NET", "modeRequested" to null, "inferenceSource" to "NONE", "reason" to "OFFLINE_PERIOD",
            "latencyMs" to offlineMs, "tokensEst" to 0, "model" to "", "online" to true, "platform" to "android",
            "bytesToCloud" to 0, "imageSentToCloud" to false, "refId" to null, "uid" to s.uid,
            "createdAt" to FieldValue.serverTimestamp(), "clientCreatedAt" to now(),
        )
        org(s).collection("routingEvents").add(m).addOnFailureListener(logFailure("offline period"))
    }

    // ---- job queue

    /** Claim protocol from docs/CONTRACT.md. Returns null when the job is not claimable (someone else has it). */
    suspend fun claimJob(s: Session, jobId: String): ClaimedJob? {
        val ref = org(s).collection("cloudJobs").document(jobId)
        return db.runTransaction(Transaction.Function<ClaimedJob?> { tx ->
            val snap = tx.get(ref)
            if (!snap.exists()) return@Function null
            val status = snap.getString("status")
            val attempts = snap.getLong("attempts")?.toInt() ?: 0
            val updated = snap.getTimestamp("updatedAt")?.toDate()?.time
            val claimable = status == "queued" ||
                (status == "error" && attempts < MAX_ATTEMPTS) ||
                (status == "running" && updated != null && now() - updated > STALE_RUNNING_MS)
            if (!claimable) return@Function null
            tx.update(ref, mapOf(
                "status" to "running", "claimedBy" to s.uid, "attempts" to attempts + 1,
                "updatedAt" to FieldValue.serverTimestamp(),
            ))
            ClaimedJob(
                jobId, snap.getString("type") ?: "", snap.getString("refId") ?: "",
                snap.getString("createdBy") ?: "", attempts + 1, snap.getString("reason") ?: "",
            )
        }).await()
    }

    suspend fun finishJob(s: Session, jobId: String, resultId: String?, error: String?) {
        val m = mutableMapOf<String, Any?>("updatedAt" to FieldValue.serverTimestamp())
        if (error == null) { m["status"] = "done"; m["resultId"] = resultId; m["error"] = null }
        else { m["status"] = "error"; m["error"] = error.take(300) }
        org(s).collection("cloudJobs").document(jobId).update(m).await()
    }

    /** Gives a claimed job back after a quota (429) hit: queued again and the attempt claimJob counted is taken back. */
    suspend fun releaseJob(s: Session, jobId: String) {
        org(s).collection("cloudJobs").document(jobId).update(mapOf(
            "status" to "queued", "claimedBy" to null, "attempts" to FieldValue.increment(-1),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
    }

    /** Only the fields the rules allow an inspector to change: secondOpinion + updatedAt. */
    suspend fun writeSecondOpinion(s: Session, inspectionId: String, so: SecondOpinion) {
        org(s).collection("inspections").document(inspectionId)
            .update(mapOf("secondOpinion" to secondOpinionToMap(so), "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    suspend fun createCapa(s: Session, batchId: String, report: JsonObject, model: String, latencyMs: Long, inspectionIds: List<String>): String {
        val ref = org(s).collection("capas").document()
        ref.set(mapOf(
            "batchId" to batchId, "report" to report.toAny(), "status" to "draft", "model" to model,
            "inferenceSource" to "IN_CLOUD", "latencyMs" to latencyMs, "inspectionIds" to inspectionIds,
            "createdBy" to s.uid, "approvedBy" to null, "approvedAt" to null, "decision" to null,
            "createdAt" to FieldValue.serverTimestamp(), "clientCreatedAt" to now(),
        )).await()
        return ref.id
    }

    companion object {
        private const val TAG = "FirestoreRepo"
        const val MAX_ATTEMPTS = 3
        const val STALE_RUNNING_MS = 5 * 60_000L
    }
}
