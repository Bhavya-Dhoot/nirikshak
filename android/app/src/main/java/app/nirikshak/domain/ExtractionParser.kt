package app.nirikshak.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

sealed interface ParseResult {
    data class Ok(val extracted: Extracted) : ParseResult
    data class Error(val message: String) : ParseResult
}

object ExtractionParser {
    private val nullish = setOf("", "null", "n/a", "na", "-")
    private val fence = Regex("```[a-zA-Z]*")

    private fun stripFences(raw: String): String {
        val t = raw.replace(fence, "").trim()
        if (t.startsWith("{")) return t
        val a = t.indexOf('{')
        val b = t.lastIndexOf('}')
        return if (a >= 0 && b > a) t.substring(a, b + 1) else t
    }

    private fun str(e: JsonElement?): String? {
        if (e == null || e is JsonNull || e !is JsonPrimitive) return null
        val s = e.content.trim()
        return if (s.lowercase() in nullish) null else s
    }

    private inline fun <reified E : Enum<E>> enumOf(e: JsonElement?, default: E): E {
        if (e == null || e is JsonNull || e !is JsonPrimitive) return default
        val s = e.content.trim()
        return enumValues<E>().firstOrNull { it.name.equals(s, ignoreCase = true) } ?: default
    }

    fun parseT1(raw: String): ParseResult {
        val obj = try {
            Json.parseToJsonElement(stripFences(raw)) as? JsonObject
                ?: return ParseResult.Error("not a JSON object")
        } catch (e: Exception) {
            return ParseResult.Error("invalid JSON: ${e.message?.take(80)}")
        }
        val c = obj["confidence"] as? JsonPrimitive
        val conf = if (c == null || c is JsonNull || c.isString) null else c.doubleOrNull
        if (conf == null || conf.isNaN()) return ParseResult.Error("confidence missing or not a number")
        return ParseResult.Ok(
            Extracted(
                batchCode = str(obj["batchCode"]),
                mfgDate = str(obj["mfgDate"]),
                expDate = str(obj["expDate"]),
                mrp = str(obj["mrp"]),
                fssaiLicence = str(obj["fssaiLicence"]),
                netQty = str(obj["netQty"]),
                vegMark = enumOf(obj["vegMark"], VegMark.UNCLEAR),
                seal = enumOf(obj["seal"], Seal.UNCLEAR),
                legibility = enumOf(obj["legibility"], Legibility.POOR),
                confidence = conf.coerceIn(0.0, 1.0),
            )
        )
    }

    fun parseT2(raw: String): DefectClass {
        val t = raw.replace(fence, "").replace("\"", "").replace("'", "").trim().uppercase()
        DefectClass.entries.firstOrNull { it.name == t }?.let { return it }
        val hits = DefectClass.entries.filter { t.contains(it.name) }
        return if (hits.size == 1) hits[0] else DefectClass.OTHER
    }
}
