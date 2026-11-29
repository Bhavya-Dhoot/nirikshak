package app.nirikshak

import app.nirikshak.ai.RoutingConfig
import app.nirikshak.ai.RoutingPolicy
import app.nirikshak.ai.Platform
import app.nirikshak.ai.RouteInput
import app.nirikshak.ai.TokenEstimator
import app.nirikshak.data.InspectionRecord
import app.nirikshak.data.SecondOpinion
import app.nirikshak.data.resolvedFailedChecks
import app.nirikshak.data.resolvedVerdict
import app.nirikshak.domain.Check
import app.nirikshak.domain.DefectClass
import app.nirikshak.domain.Reason
import app.nirikshak.domain.Verdict
import app.nirikshak.domain.ExtractionParser
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.ParseResult
import app.nirikshak.domain.Severity
import app.nirikshak.domain.Sku
import app.nirikshak.domain.Task
import app.nirikshak.domain.Validator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Runs every case in shared/test_vectors.json. Failures name the case. */
class VectorsTest {
    private val root: JsonObject = Json.parseToJsonElement(
        File(requireNotNull(System.getProperty("nirikshak.vectors")) { "nirikshak.vectors not set" }).readText()
    ).jsonObject

    private val topCfg = root["cfg"]!!.jsonObject

    private fun cfgFrom(override: JsonObject?): RoutingConfig {
        val m = JsonObject(topCfg + (override ?: JsonObject(emptyMap())))
        return RoutingConfig(
            ondeviceConfThreshold = m["ondevice_conf_threshold"]!!.jsonPrimitive.doubleOrNull!!,
            criticalAlwaysCloud = m["critical_always_cloud"]!!.jsonPrimitive.booleanOrNull!!,
            maxOndeviceTokensAndroid = m["max_ondevice_tokens_android"]!!.jsonPrimitive.intOrNull!!,
            maxOndeviceTokensWeb = m["max_ondevice_tokens_web"]!!.jsonPrimitive.intOrNull!!,
            capaTriggerFailCount = m["capa_trigger_fail_count"]!!.jsonPrimitive.intOrNull!!,
        )
    }

    private fun JsonElement?.strOrNull(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

    private fun run(section: String, cases: JsonArray, body: (JsonObject) -> Unit) {
        val failures = mutableListOf<String>()
        cases.forEachIndexed { idx, c ->
            val obj = c.jsonObject
            val name = obj["name"].strOrNull() ?: "#$idx"
            try {
                body(obj)
            } catch (t: Throwable) {
                failures += "[$section] case '$name': ${t.message}"
            }
        }
        println("VECTORS $section: ${cases.size - failures.size}/${cases.size} passed")
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
        counts[section] = cases.size
    }

    @Test
    fun validator() {
        val v = root["validator"]!!.jsonObject
        val today = LocalDate.parse(v["today"]!!.jsonPrimitive.content)
        val base = v["baseExtracted"]!!.jsonObject
        val skus = root["skus"]!!.jsonObject
        run("validator", v["cases"]!!.jsonArray) { c ->
            val merged = JsonObject(base + (c["override"]?.jsonObject ?: JsonObject(emptyMap())))
            val extracted = when (val r = ExtractionParser.parseT1(merged.toString())) {
                is ParseResult.Ok -> r.extracted
                is ParseResult.Error -> error("fixture did not parse: ${r.message}")
            }
            val sku = Json.decodeFromJsonElement(Sku.serializer(), skus[c["sku"].strOrNull() ?: "oat"]!!)
            val res = Validator.validate(extracted, sku, today)
            val exp = c["expect"]!!.jsonObject
            assertEquals("verdict", exp["verdict"]!!.jsonPrimitive.content, res.verdict.name)
            assertEquals("severity", exp["severity"]!!.jsonPrimitive.content, res.severity.name)
            val failed = res.checks.filter { !it.pass }.map { it.id }
            assertEquals("failedChecks", exp["failedChecks"]!!.jsonArray.map { it.jsonPrimitive.content }, failed)
            res.checks.forEach { assertEquals("severity null iff pass (${it.id})", it.pass, it.severity == null) }
        }
    }

    @Test
    fun decide() = run("decide", root["decide"]!!.jsonArray) { c ->
        val i = c["in"]!!.jsonObject
        val input = RouteInput(
            task = Task.valueOf(i["task"]!!.jsonPrimitive.content),
            platform = Platform.valueOf(i["platform"]!!.jsonPrimitive.content),
            online = i["online"]!!.jsonPrimitive.booleanOrNull!!,
            tokensEst = i["tokensEst"]!!.jsonPrimitive.intOrNull!!,
            needsCapability = i["needsCapability"]?.jsonPrimitive?.booleanOrNull ?: false,
            forceCloud = i["forceCloud"]?.jsonPrimitive?.booleanOrNull ?: false,
        )
        val d = RoutingPolicy.decide(input, cfgFrom(c["cfg"]?.jsonObject))
        val e = c["expect"]!!.jsonObject
        assertEquals("mode", e["mode"].strOrNull(), d.mode.name)
        assertEquals("reason", e["reason"].strOrNull(), d.reason.name)
    }

    @Test
    fun afterT1() = run("afterT1", root["afterT1"]!!.jsonArray) { c ->
        val i = c["in"]!!.jsonObject
        val d = RoutingPolicy.afterT1(
            InferenceSource.valueOf(i["inferenceSource"]!!.jsonPrimitive.content),
            i["confidence"]!!.jsonPrimitive.doubleOrNull!!,
            Severity.valueOf(i["severity"]!!.jsonPrimitive.content),
            cfgFrom(c["cfg"]?.jsonObject),
        )
        val e = c["expect"]!!.jsonObject
        assertEquals("secondOpinion", e["secondOpinion"]!!.jsonPrimitive.booleanOrNull, d.secondOpinion)
        assertEquals("reason", e["reason"].strOrNull(), d.reason?.name)
    }

    @Test
    fun onSchemaFailure() = run("onSchemaFailure", root["onSchemaFailure"]!!.jsonArray) { c ->
        val i = c["in"]!!.jsonObject
        val d = RoutingPolicy.onSchemaFailure(
            i["attempt"]!!.jsonPrimitive.intOrNull!!,
            i["online"]!!.jsonPrimitive.booleanOrNull!!,
            i["alreadyCloud"]!!.jsonPrimitive.booleanOrNull!!,
        )
        val e = c["expect"]!!.jsonObject
        assertEquals("action", e["action"].strOrNull(), d.action.name)
        assertEquals("reason", e["reason"].strOrNull(), d.reason.name)
    }

    @Test
    fun shouldQueueCapa() = run("shouldQueueCapa", root["shouldQueueCapa"]!!.jsonArray) { c ->
        val i = c["in"]!!.jsonObject
        val r = RoutingPolicy.shouldQueueCapa(
            i["failCount"]!!.jsonPrimitive.intOrNull!!,
            i["threshold"]!!.jsonPrimitive.intOrNull!!,
            i["capaJobExists"]!!.jsonPrimitive.booleanOrNull!!,
        )
        assertEquals("result for $i", c["expect"]!!.jsonPrimitive.booleanOrNull, r)
    }

    @Test
    fun tokenEstimate() = run("tokenEstimate", root["tokenEstimate"]!!.jsonArray) { c ->
        val i = c["in"]!!.jsonObject
        val r = TokenEstimator.estimate(i["text"]!!.jsonPrimitive.content, i["images"]!!.jsonPrimitive.intOrNull!!)
        assertEquals("estimate for $i", c["expect"]!!.jsonPrimitive.intOrNull, r)
    }

    @Test
    fun parse() = run("parse", root["parse"]!!.jsonArray) { c ->
        val e = c["expect"]!!.jsonObject
        val r = ExtractionParser.parseT1(c["raw"]!!.jsonPrimitive.content)
        if (e["ok"]!!.jsonPrimitive.booleanOrNull == true) {
            assertTrue("expected ok but got $r", r is ParseResult.Ok)
            val want = Json.decodeFromJsonElement(Extracted.serializer(), e["extracted"]!!)
            assertEquals("extracted", want, (r as ParseResult.Ok).extracted)
        } else {
            assertTrue("expected error but got $r", r is ParseResult.Error)
        }
    }

    @Test
    fun parseT2() = run("parseT2", root["parseT2"]!!.jsonArray) { c ->
        val raw = c["raw"]!!.jsonPrimitive.content
        assertEquals("class for '$raw'", DefectClass.valueOf(c["expect"]!!.jsonPrimitive.content), ExtractionParser.parseT2(raw))
    }

    @Test
    fun resolvedVerdict() = run("resolvedVerdict", root["resolvedVerdict"]!!.jsonArray) { c ->
        fun checks(a: JsonElement?) = (a as? JsonArray)?.map { Check(it.jsonObject["id"]!!.jsonPrimitive.content, it.jsonObject["pass"]!!.jsonPrimitive.booleanOrNull!!, "") }
        val i = c["in"]!!.jsonObject
        val so = (i["secondOpinion"] as? JsonObject)?.let {
            SecondOpinion(
                status = it["status"]!!.jsonPrimitive.content, reason = "NO_LOCAL_MODEL", imageSent = true, queuedAt = 0L,
                checks = checks(it["checks"]), verdict = it["verdict"].strOrNull()?.let { v -> Verdict.valueOf(v) },
            )
        }
        val rec = InspectionRecord(
            id = "x", batchId = "b", skuId = "s", line = "L1", shift = "A",
            extracted = if (i["extracted"] is JsonObject) Extracted(confidence = 0.9) else null, checks = checks(i["checks"])!!,
            verdict = Verdict.valueOf(i["verdict"]!!.jsonPrimitive.content), severity = Severity.NONE, confidence = null,
            inferenceSource = InferenceSource.NONE, model = "", latencyMs = 0, tokensEst = 0, routingReason = Reason.NO_LOCAL_MODEL,
            createdOffline = true, defectClass = null, note = null, secondOpinion = so, clientCreatedAt = 0L, synced = true, localImagePath = null,
        )
        val exp = c["expect"]!!.jsonObject
        assertEquals("verdict", exp["verdict"]!!.jsonPrimitive.content, resolvedVerdict(rec).name)
        assertEquals("failedChecks", exp["failedChecks"]!!.jsonArray.map { it.jsonPrimitive.content }, resolvedFailedChecks(rec))
    }

    companion object {
        private val counts = mutableMapOf<String, Int>()
    }
}
