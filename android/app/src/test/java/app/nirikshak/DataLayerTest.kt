@file:OptIn(com.google.firebase.ai.type.PublicPreviewAPI::class)

package app.nirikshak

import app.nirikshak.ai.ModelOutputException
import app.nirikshak.ai.OnDeviceErrors
import app.nirikshak.ai.OnDeviceFailure
import app.nirikshak.ai.Prompts
import app.nirikshak.ai.ResponseParsers
import app.nirikshak.ai.mapInferenceSource
import app.nirikshak.ai.mapModelOption
import app.nirikshak.ai.mapModelStatus
import app.nirikshak.data.CloudJobQueue
import app.nirikshak.data.Disagreement
import app.nirikshak.data.EvalCompare
import app.nirikshak.data.ModelState
import app.nirikshak.data.RemoteConfigRepo
import app.nirikshak.data.SecondOpinion
import app.nirikshak.data.SecondOpinionResult
import app.nirikshak.data.mapToSecondOpinion
import app.nirikshak.data.secondOpinionToMap
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Legibility
import app.nirikshak.domain.Seal
import app.nirikshak.domain.Sku
import app.nirikshak.domain.VegMark
import app.nirikshak.domain.Verdict
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.OnDeviceModelOption
import com.google.mlkit.genai.common.GenAiException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PromptsTest {
    private val prompts = Prompts(File("../../shared/prompts.json").readText())
    private val sku = Sku("sku-oat-cookies-200", "Sunrise Oat Cookies 200 g", "200 g", 90)

    @Test fun fillReplacesKnownKeysOnly() {
        assertEquals("a=1 {b, c} {zz}", Prompts.fill("a={a} {b, c} {zz}", mapOf("a" to "1")))
    }

    @Test fun fillIsSinglePass() {
        // a value containing another placeholder must not be substituted again
        assertEquals("x={b} y=2", Prompts.fill("x={a} y={b}", mapOf("a" to "{b}", "b" to "2")))
    }

    @Test fun t1FillsSkuNameAndNetQty() {
        val p = prompts.t1("v1", sku)
        assertTrue(p.contains("SKU: Sunrise Oat Cookies 200 g. Expected net quantity: 200 g."))
        assertFalse(p.contains("{sku_name}"))
        assertFalse(p.contains("{net_qty}"))
    }

    @Test fun t1UnknownVersionFallsBackToV1() {
        assertEquals(prompts.t1("v1", sku), prompts.t1("v99", sku))
    }

    @Test fun t1ShortVariant() {
        assertEquals("Read the pack label. Return JSON only. Use null for anything not visible. SKU: Sunrise Oat Cookies 200 g.", prompts.t1Short(sku))
    }

    @Test fun t2QuotesTheNote() {
        assertTrue(prompts.t2("seal is leaking").contains("Note: \"seal is leaking\""))
    }

    @Test fun t3KeepsLiteralBracesInInstructions() {
        val p = prompts.t3("{\"id\":1}", "{\"e\":2}", "[]")
        assertTrue(p.contains("disagreements (list of {field, deviceValue, yourValue})"))
        assertTrue(p.contains("SKU spec: {\"id\":1}"))
        assertTrue(p.contains("On-device reading: {\"e\":2}"))
        assertTrue(p.contains("Rule results: []"))
    }

    @Test fun t6AndT4Fill() {
        assertTrue(prompts.t6("[x]", "Millet").contains("Failed checks: [x]. SKU: Millet."))
        assertTrue(prompts.t4("{b}", "[i]").contains("Inspections: [i]"))
    }
}

class SdkMappingTest {
    @Test fun inferenceSourceMapsToContractEnum() {
        assertEquals(InferenceSource.ON_DEVICE, mapInferenceSource(com.google.firebase.ai.InferenceSource.ON_DEVICE))
        assertEquals(InferenceSource.IN_CLOUD, mapInferenceSource(com.google.firebase.ai.InferenceSource.IN_CLOUD))
        assertEquals(InferenceSource.NONE, mapInferenceSource(null))
    }

    @Test fun modelStatusMapsToModelState() {
        assertEquals(ModelState.AVAILABLE, mapModelStatus(OnDeviceModelStatus.AVAILABLE))
        assertEquals(ModelState.DOWNLOADABLE, mapModelStatus(OnDeviceModelStatus.DOWNLOADABLE))
        assertEquals(ModelState.DOWNLOADING, mapModelStatus(OnDeviceModelStatus.DOWNLOADING))
        assertEquals(ModelState.UNAVAILABLE, mapModelStatus(OnDeviceModelStatus.UNAVAILABLE))
        assertEquals(ModelState.UNAVAILABLE, mapModelStatus(null))
    }

    @Test fun modelCategoryMapsToOption() {
        assertEquals(OnDeviceModelOption.PREVIEW, mapModelOption("PREVIEW"))
        assertEquals(OnDeviceModelOption.PREVIEW_FAST, mapModelOption(" preview_fast "))
        assertEquals(OnDeviceModelOption.STABLE, mapModelOption("STABLE"))
        assertEquals(OnDeviceModelOption.STABLE, mapModelOption("nonsense"))
    }
}

class OnDeviceErrorsTest {
    @Test fun codeTable() {
        val table = mapOf(
            9 to OnDeviceFailure.BUSY, 27 to OnDeviceFailure.QUOTA_EXCEEDED, 30 to OnDeviceFailure.BACKGROUND_BLOCKED,
            8 to OnDeviceFailure.NOT_AVAILABLE, -101 to OnDeviceFailure.NOT_AVAILABLE, 604 to OnDeviceFailure.NOT_AVAILABLE,
            12 to OnDeviceFailure.INVALID_REQUEST, -102 to OnDeviceFailure.INVALID_REQUEST, -100 to OnDeviceFailure.INVALID_REQUEST,
            -104 to OnDeviceFailure.STRUCTURED_OUTPUT, -105 to OnDeviceFailure.STRUCTURED_OUTPUT, -106 to OnDeviceFailure.STRUCTURED_OUTPUT,
            0 to OnDeviceFailure.OTHER, 4 to OnDeviceFailure.OTHER,
        )
        table.forEach { (code, expected) -> assertEquals("code $code", expected, OnDeviceErrors.classifyCode(code)) }
    }

    @Test fun findsGenAiCodeDownTheCauseChain() {
        val busy = GenAiException(RuntimeException("inner"), 9)
        val wrapped = IllegalStateException("outer", RuntimeException("sdk wrapper", busy))
        assertEquals(9, OnDeviceErrors.errorCodeOf(wrapped))
        assertEquals(OnDeviceFailure.BUSY, OnDeviceErrors.classify(wrapped))
    }

    @Test fun quotaAndBackgroundThroughWrapper() {
        assertEquals(OnDeviceFailure.QUOTA_EXCEEDED, OnDeviceErrors.classify(RuntimeException("w", GenAiException(RuntimeException(), 27))))
        assertEquals(OnDeviceFailure.BACKGROUND_BLOCKED, OnDeviceErrors.classify(RuntimeException("w", GenAiException(RuntimeException(), 30))))
    }

    @Test fun noGenAiExceptionIsOther() {
        assertNull(OnDeviceErrors.errorCodeOf(RuntimeException("x", RuntimeException("y"))))
        assertEquals(OnDeviceFailure.OTHER, OnDeviceErrors.classify(RuntimeException("x")))
    }

    @Test fun routingFailuresAreTheOnesTheRouterMustHandle() {
        assertTrue(OnDeviceErrors.isRoutingFailure(OnDeviceFailure.BUSY))
        assertTrue(OnDeviceErrors.isRoutingFailure(OnDeviceFailure.BACKGROUND_BLOCKED))
        assertFalse(OnDeviceErrors.isRoutingFailure(OnDeviceFailure.STRUCTURED_OUTPUT))
        assertFalse(OnDeviceErrors.isRoutingFailure(OnDeviceFailure.OTHER))
    }

    @Test fun busyBackoffIs250_500_1000() {
        assertEquals(listOf(250L, 500L, 1000L), OnDeviceErrors.BUSY_BACKOFF_MS)
    }
}

class EvalCompareTest {
    private val truth = mapOf(
        "batchCode" to "MI2211A60", "mfgDate" to "2026-11-22", "expDate" to "2027-08-19", "mrp" to "Rs 20.00",
        "fssaiLicence" to "11815908301661", "netQty" to "40 g", "vegMark" to "PRESENT", "seal" to "INTACT",
    )

    private fun ex(
        batch: String? = "MI2211A60", mfg: String? = "2026-11-22", exp: String? = "2027-08-19", mrp: String? = "Rs 20.00",
        fssai: String? = "11815908301661", qty: String? = "40 g", veg: VegMark = VegMark.PRESENT, seal: Seal = Seal.INTACT,
    ) = Extracted(batch, mfg, exp, mrp, fssai, qty, veg, seal, Legibility.GOOD, 0.9)

    @Test fun allEightCorrect() = assertEquals(8, EvalCompare.fieldsCorrect(ex(), truth))

    @Test fun trimAndCaseInsensitive() =
        assertEquals(8, EvalCompare.fieldsCorrect(ex(batch = "  mi2211a60 ", mrp = "RS 20.00"), truth))

    @Test fun netQtyIsNormalised() {
        assertEquals(8, EvalCompare.fieldsCorrect(ex(qty = "40g"), truth))
        assertEquals(8, EvalCompare.fieldsCorrect(ex(qty = "40 GRAMS"), truth))
        assertEquals(7, EvalCompare.fieldsCorrect(ex(qty = "40 ml"), truth))
    }

    @Test fun fssaiSpacesRemoved() =
        assertEquals(8, EvalCompare.fieldsCorrect(ex(fssai = "1181 5908 3016 61"), truth))

    @Test fun nullAndWrongValuesDoNotCount() {
        assertEquals(6, EvalCompare.fieldsCorrect(ex(exp = null, veg = VegMark.UNCLEAR), truth))
        assertEquals(7, EvalCompare.fieldsCorrect(ex(seal = Seal.DAMAGED), truth))
    }

    @Test fun nullTruthMatchesNullReading() {
        val t = truth + ("mrp" to null)
        assertEquals(8, EvalCompare.fieldsCorrect(ex(mrp = null), t))
        assertEquals(7, EvalCompare.fieldsCorrect(ex(mrp = "Rs 20"), t))
    }
}

class ResponseAndCodecTest {
    private val t3Json = """
        ```json
        {"batchCode":"B1","mfgDate":"2026-11-22","expDate":"2027-01-01","mrp":"Rs 20","fssaiLicence":"11815908301661",
         "netQty":"40 g","vegMark":"PRESENT","seal":"DAMAGED","legibility":"GOOD","confidence":0.9,
         "agreesWithDevice":false,
         "disagreements":[{"field":"seal","deviceValue":"INTACT","yourValue":"DAMAGED"},{"deviceValue":"x"}],
         "recommendation":"hold_pack","reason":"Seal torn"}
        ```
    """.trimIndent()

    @Test fun parsesT3WithFencesAndSkipsBadDisagreements() {
        val r = ResponseParsers.parseT3(t3Json)
        assertEquals(Seal.DAMAGED, r.extracted.seal)
        assertFalse(r.agreesWithDevice)
        assertEquals(listOf(Disagreement("seal", "INTACT", "DAMAGED")), r.disagreements)
        assertEquals("HOLD_PACK", r.recommendation)
        assertEquals("Seal torn", r.reason)
    }

    @Test fun t3UnknownRecommendationBecomesReinspect() {
        val r = ResponseParsers.parseT3("""{"vegMark":"PRESENT","seal":"INTACT","legibility":"GOOD","confidence":0.5,"recommendation":"SHRUG"}""")
        assertEquals("REINSPECT", r.recommendation)
    }

    @Test(expected = ModelOutputException::class)
    fun t3WithoutConfidenceFails() {
        ResponseParsers.parseT3("""{"vegMark":"PRESENT"}""")
    }

    @Test fun capaRequiresAllKeys() {
        val ok = """{"problemStatement":"p","suspectedRootCauses":[],"containment":[],"correctiveActions":[],"preventiveActions":[],"holdBatch":true,"rationale":"r"}"""
        assertEquals(JsonPrimitive(true), ResponseParsers.parseCapa("```json\n$ok\n```")["holdBatch"])
        try {
            ResponseParsers.parseCapa("""{"problemStatement":"p"}""")
            org.junit.Assert.fail("expected ModelOutputException")
        } catch (e: ModelOutputException) {
            assertTrue(e.message!!.contains("rationale"))
        }
    }

    @Test fun deferredReadRecommendationMapping() {
        assertEquals("HOLD_PACK", CloudJobQueue.recommendationFor(Verdict.FAIL))
        assertEquals("REINSPECT", CloudJobQueue.recommendationFor(Verdict.NEEDS_REVIEW))
        assertEquals("ACCEPT", CloudJobQueue.recommendationFor(Verdict.PASS))
    }

    @Test fun secondOpinionRoundTripsThroughFirestoreMaps() {
        val ex = Extracted("B1", null, "2027-01", "Rs 20", null, "40 g", VegMark.PRESENT, Seal.INTACT, Legibility.GOOD, 0.8)
        val so = SecondOpinion(
            status = "done", reason = "NO_LOCAL_MODEL", imageSent = true, queuedAt = 123L,
            result = SecondOpinionResult(ex, false, listOf(Disagreement("seal", null, "DAMAGED")), "HOLD_PACK", "why"),
            checks = emptyList(), verdict = Verdict.FAIL, severity = app.nirikshak.domain.Severity.CRITICAL,
            model = "m", latencyMs = 900L, completedAt = 456L,
        )
        assertEquals(so, mapToSecondOpinion(secondOpinionToMap(so)))
        val queued = SecondOpinion("queued", "LOW_CONFIDENCE", false, 5L)
        assertEquals(queued, mapToSecondOpinion(secondOpinionToMap(queued)))
        // only the fields the rules allow are ever written, and a queued doc carries no result keys
        assertEquals(setOf("status", "reason", "imageSent", "queuedAt"), secondOpinionToMap(queued).keys)
    }
}

class RemoteConfigDefaultsTest {
    @Test fun inAppDefaultsEqualTheTemplate() {
        val tpl = Json.parseToJsonElement(File("../../firebase/remoteconfig.template.json").readText())
            .jsonObject["parameters"]!!.jsonObject
        val defaults = RemoteConfigRepo.DEFAULTS
        assertEquals(tpl.keys, defaults.keys)
        tpl.forEach { (k, v) ->
            val want = (v.jsonObject["defaultValue"]!!.jsonObject["value"] as JsonPrimitive).content
            val got = defaults.getValue(k)
            val same = if (got is Number) want.toDouble() == got.toDouble() else want == got.toString()
            assertTrue("default of $k: template=$want app=$got", same)
        }
    }
}
