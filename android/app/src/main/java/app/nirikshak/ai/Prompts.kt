package app.nirikshak.ai

import app.nirikshak.domain.Sku
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Loads shared/prompts.json (bundled as an asset) and fills the {placeholders}. */
class Prompts(json: String) {
    private val root: JsonObject = Json.parseToJsonElement(json).jsonObject

    fun template(task: String, version: String): String {
        val t = root[task]?.jsonObject ?: error("no prompt for $task")
        return (t[version] ?: t["v1"] ?: error("no prompt $task/$version")).jsonPrimitive.content
    }

    fun t1(version: String, sku: Sku): String =
        fill(template("T1", version), mapOf("sku_name" to sku.name, "net_qty" to sku.netQty))

    fun t1Short(sku: Sku): String = fill(template("T1", "short"), mapOf("sku_name" to sku.name))

    fun t2(note: String): String = fill(template("T2", "v1"), mapOf("note" to note))

    fun t3(skuJson: String, extractedJson: String, checksJson: String): String = fill(
        template("T3", "v1"),
        mapOf("sku_json" to skuJson, "extracted_json" to extractedJson, "checks_json" to checksJson),
    )

    fun t4(batchJson: String, inspectionsJson: String): String =
        fill(template("T4", "v1"), mapOf("batch_json" to batchJson, "inspections_json" to inspectionsJson))

    fun t6(failedChecksJson: String, skuName: String): String =
        fill(template("T6", "v1"), mapOf("failed_checks_json" to failedChecksJson, "sku_name" to skuName))

    companion object {
        private val placeholder = Regex("""\{(\w+)\}""")

        /** Single pass, so a value that itself contains "{x}" is never re-substituted. Unknown braces stay. */
        fun fill(template: String, vars: Map<String, String>): String =
            placeholder.replace(template) { m -> vars[m.groupValues[1]] ?: m.value }
    }
}
