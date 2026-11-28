package app.nirikshak.ai

import app.nirikshak.data.Disagreement
import app.nirikshak.domain.ExtractionParser
import app.nirikshak.domain.Extracted
import app.nirikshak.domain.ParseResult
import com.google.firebase.ai.annotations.Generable
import com.google.firebase.ai.annotations.Guide
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Hybrid (on-device capable) structured output needs @Generable data classes processed by the Firebase KSP
 * processor; these mirror shared/schemas.json T1 and T2. Annotations only, no SDK calls.
 */
@Serializable
@Generable(description = "Fields read from a packaged food label photo")
data class T1Reading(
    @Guide(description = "Batch or lot code exactly as printed, or null if not visible")
    val batchCode: String? = null,
    @Guide(description = "Manufacturing date, YYYY-MM-DD if the day is printed else YYYY-MM, or null")
    val mfgDate: String? = null,
    @Guide(description = "Expiry or best-before date, YYYY-MM-DD if the day is printed else YYYY-MM, or null")
    val expDate: String? = null,
    @Guide(description = "MRP as printed, or null")
    val mrp: String? = null,
    @Guide(description = "FSSAI licence number (14 digits), or null")
    val fssaiLicence: String? = null,
    @Guide(description = "Net quantity as printed, for example 200 g, or null")
    val netQty: String? = null,
    @Guide(description = "Veg mark visibility", enumValues = ["PRESENT", "ABSENT", "UNCLEAR"])
    val vegMark: String = "UNCLEAR",
    @Guide(description = "Sealed edge or tear strip: INTACT if closed with no tear, cut or opening; DAMAGED if torn, cut or open; UNCLEAR only if the sealed edge is not in the photo", enumValues = ["INTACT", "DAMAGED", "UNCLEAR"])
    val seal: String = "UNCLEAR",
    @Guide(description = "Print legibility", enumValues = ["GOOD", "POOR"])
    val legibility: String = "POOR",
    @Guide(description = "How sure you are of the whole reading, 0 to 1", minimum = 0.0, maximum = 1.0)
    val confidence: Double = 0.0,
) {
    companion object
}

/** T2 wraps the enum in a data class: on-device inference does not support root-level enum schemas. */
@Serializable
@Generable(description = "Defect class of a factory defect note")
data class T2Reading(
    @Guide(
        description = "Exactly one defect class",
        enumValues = ["SEAL_LEAK", "LABEL_MISPRINT", "EXPIRY_MISSING", "UNDERFILL", "FOREIGN_MATTER", "PACK_DAMAGE", "OTHER"],
    )
    val defectClass: String = "OTHER",
) {
    companion object
}

/** shared/schemas.json as text, appended to cloud-only JSON prompts (T3, T4). */
class Schemas(json: String) {
    private val root: JsonObject = Json.parseToJsonElement(json).jsonObject
    fun schemaText(task: String): String = (root[task] ?: error("no schema for $task")).toString()
}

data class T3Parsed(
    val extracted: Extracted,
    val agreesWithDevice: Boolean,
    val disagreements: List<Disagreement>,
    val recommendation: String,
    val reason: String,
)

class ModelOutputException(message: String) : Exception(message)

object ResponseParsers {
    private val recs = setOf("HOLD_PACK", "REINSPECT", "ACCEPT")
    private val lenient = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun objectOf(raw: String, what: String): JsonObject {
        val t = raw.replace(Regex("```[a-zA-Z]*"), "").trim()
        val a = t.indexOf('{')
        val b = t.lastIndexOf('}')
        if (a < 0 || b <= a) throw ModelOutputException("$what: no JSON object")
        return try {
            lenient.parseToJsonElement(t.substring(a, b + 1)).jsonObject
        } catch (e: Exception) {
            throw ModelOutputException("$what: invalid JSON")
        }
    }

    private fun nullable(e: JsonElement?): String? =
        if (e == null || e is JsonNull) null else (e as? JsonPrimitive)?.content

    /** T3 = the T1 extraction plus agreesWithDevice / disagreements / recommendation / reason. */
    fun parseT3(raw: String): T3Parsed {
        val ex = when (val r = ExtractionParser.parseT1(raw)) {
            is ParseResult.Ok -> r.extracted
            is ParseResult.Error -> throw ModelOutputException("T3 extraction: ${r.message}")
        }
        val obj = objectOf(raw, "T3")
        val agrees = (obj["agreesWithDevice"] as? JsonPrimitive)?.booleanOrNull ?: false
        val dis = (obj["disagreements"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val field = nullable(o["field"]) ?: return@mapNotNull null
            Disagreement(field, nullable(o["deviceValue"]), nullable(o["yourValue"]))
        }
        val rec = (nullable(obj["recommendation"]) ?: "").trim().uppercase().let { if (it in recs) it else "REINSPECT" }
        return T3Parsed(ex, agrees, dis, rec, (nullable(obj["reason"]) ?: "").trim())
    }

    /** Returns the CAPA report object (the T4 schema) after checking its required keys are present. */
    fun parseCapa(raw: String): JsonObject {
        val obj = objectOf(raw, "CAPA")
        val required = listOf(
            "problemStatement", "suspectedRootCauses", "containment", "correctiveActions",
            "preventiveActions", "holdBatch", "rationale",
        )
        val missing = required.filter { obj[it] == null }
        if (missing.isNotEmpty()) throw ModelOutputException("CAPA: missing $missing")
        return obj
    }
}
