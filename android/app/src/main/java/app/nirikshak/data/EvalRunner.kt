package app.nirikshak.data

import android.content.Context
import android.graphics.BitmapFactory
import app.nirikshak.ai.CallEnv
import app.nirikshak.ai.HybridRouter
import app.nirikshak.ai.QuotaException
import app.nirikshak.ai.T1Outcome
import app.nirikshak.ai.friendlyAiError
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Sku
import app.nirikshak.domain.Validator
import app.nirikshak.domain.Verdict
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.time.LocalDate

/** The eight truth fields in label_manifest.json and how each is compared. */
object EvalCompare {
    val FIELDS = listOf("batchCode", "mfgDate", "expDate", "mrp", "fssaiLicence", "netQty", "vegMark", "seal")

    private fun norm(field: String, v: String?): String? {
        val t = v?.trim() ?: return null
        return when (field) {
            "netQty" -> Validator.normaliseQty(t)
            "fssaiLicence" -> t.replace(" ", "").lowercase()
            else -> t.lowercase()
        }
    }

    fun read(field: String, e: Extracted): String? = when (field) {
        "batchCode" -> e.batchCode; "mfgDate" -> e.mfgDate; "expDate" -> e.expDate; "mrp" -> e.mrp
        "fssaiLicence" -> e.fssaiLicence; "netQty" -> e.netQty; "vegMark" -> e.vegMark.name; "seal" -> e.seal.name
        else -> null
    }

    fun fieldCorrect(field: String, extracted: Extracted, truth: String?): Boolean =
        norm(field, read(field, extracted)) == norm(field, truth)

    fun fieldsCorrect(extracted: Extracted, truth: Map<String, String?>): Int =
        FIELDS.count { fieldCorrect(it, extracted, truth[it]) }
}

/**
 * Runs T1 over the bundled seed labels and writes `eval-<timestamp>.json`. No Firestore writes (routing events off).
 * forceCloud routes through RoutingPolicy (FORCED_CLOUD); otherwise the normal policy decides, so with a local model the
 * rows are on-device and without one they are cloud.
 */
class EvalRunner(
    private val context: Context,
    private val router: HybridRouter,
    private val env: () -> CallEnv,
    private val loadSkus: () -> List<Sku>,
) {
    private companion object { const val CLOUD_SPACING_MS = 4_500L }

    private class Item(val file: String, val skuId: String, val expectedVerdict: Verdict, val expectedFailed: String?, val truth: Map<String, String?>)

    private fun readAsset(path: String): String = context.assets.open(path).bufferedReader().use { it.readText() }

    private fun manifest(): List<Item> = Json.parseToJsonElement(readAsset("seed/label_manifest.json")).jsonArray.map { e ->
        val o = e.jsonObject
        val truth = o["truth"]!!.jsonObject.mapValues { (_, v) -> (v as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content }
        Item(
            file = (o["file"] as JsonPrimitive).content, skuId = (o["skuId"] as JsonPrimitive).content,
            expectedVerdict = Verdict.valueOf((o["expectedVerdict"] as JsonPrimitive).content),
            expectedFailed = (o["expectedFailedCheck"] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content,
            truth = truth,
        )
    }

    suspend fun run(forceCloud: Boolean, onProgress: (done: Int, total: Int) -> Unit): List<EvalRow> {
        val items = manifest()
        val skus = loadSkus().associateBy { it.id }
        val today = LocalDate.now()
        val rows = mutableListOf<EvalRow>()
        var lastCloudStart = 0L
        onProgress(0, items.size)
        for ((i, item) in items.withIndex()) {
            rows += try {
                val sku = skus[item.skuId] ?: error("unknown sku ${item.skuId}")
                val bmp = context.assets.open("seed/labels/${item.file}").use { BitmapFactory.decodeStream(it) }
                    ?: error("cannot decode ${item.file}")
                // Free tier allows 15 requests/min: keep cloud calls 4.5 s apart, and after a 429 wait Google's delay once.
                suspend fun call(): T1Outcome {
                    val e = env()
                    val cloud = forceCloud || e.model.state != ModelState.AVAILABLE
                    if (cloud) {
                        val wait = lastCloudStart + CLOUD_SPACING_MS - SystemClock.elapsedRealtime()
                        if (wait > 0) delay(wait)
                        lastCloudStart = SystemClock.elapsedRealtime()
                    }
                    return router.extractT1(bmp, sku, e.copy(forceCloud = forceCloud, logEvents = false, refId = null))
                }
                var o = call()
                val quotaWait = o.quotaRetryMs
                if (quotaWait != null) { delay(quotaWait + 500); o = call() }
                val ex = o.extracted
                if (ex == null) {
                    EvalRow(item.file, item.skuId, item.expectedVerdict, item.expectedFailed, null, emptyList(), 0, EvalCompare.FIELDS.size,
                        o.inferenceSource, o.model, o.latencyMs,
                        o.quotaRetryMs?.let { QuotaException(it).message } ?: "No reading (${o.reason})")
                } else {
                    val v = Validator.validate(ex, sku, today)
                    EvalRow(item.file, item.skuId, item.expectedVerdict, item.expectedFailed, v.verdict,
                        v.checks.filter { !it.pass }.map { it.id }, EvalCompare.fieldsCorrect(ex, item.truth),
                        EvalCompare.FIELDS.size, o.inferenceSource, o.model, o.latencyMs, null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EvalRow(item.file, item.skuId, item.expectedVerdict, item.expectedFailed, null, emptyList(), 0,
                    EvalCompare.FIELDS.size, InferenceSource.NONE, "", 0, friendlyAiError(e))
            }
            onProgress(i + 1, items.size)
        }
        writeJson(rows, forceCloud)
        return rows
    }

    private fun writeJson(rows: List<EvalRow>, forceCloud: Boolean) {
        val dir = context.getExternalFilesDir("eval") ?: File(context.filesDir, "eval").also { it.mkdirs() }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
        val doc = buildJsonObject {
            put("generatedAt", stamp)
            put("forceCloud", forceCloud)
            put("rows", buildJsonArray {
                rows.forEach { r ->
                    add(buildJsonObject {
                        put("file", r.file); put("skuId", r.skuId)
                        put("expectedVerdict", r.expectedVerdict.name); put("expectedFailedCheck", r.expectedFailedCheck)
                        put("verdict", r.verdict?.name)
                        put("failedChecks", buildJsonArray { r.failedChecks.forEach { add(JsonPrimitive(it)) } })
                        put("fieldsCorrect", r.fieldsCorrect); put("fieldsTotal", r.fieldsTotal)
                        put("inferenceSource", r.inferenceSource.name); put("model", r.model)
                        put("latencyMs", r.latencyMs); put("error", r.error)
                    })
                }
            })
        }
        File(dir, "eval-$stamp.json").writeText(doc.toString())
    }
}
