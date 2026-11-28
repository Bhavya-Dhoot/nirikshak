package app.nirikshak.domain

import kotlinx.serialization.Serializable

@Serializable enum class Verdict { PASS, FAIL, NEEDS_REVIEW }
@Serializable enum class Severity { CRITICAL, MAJOR, MINOR, NONE }
@Serializable enum class CheckSeverity { CRITICAL, MAJOR, MINOR, REVIEW }
@Serializable enum class InferenceSource { ON_DEVICE, IN_CLOUD, NONE }
@Serializable enum class Task { T1, T2, T3, T4, T5, T6, NET }
@Serializable enum class Mode { PREFER_ON_DEVICE, ONLY_IN_CLOUD, QUEUE }
@Serializable enum class Reason {
    CAPABILITY, SIZE, POLICY, DEFAULT_LOCAL, OFFLINE_QUEUED, FORCED_CLOUD, SCHEMA_RETRY, SCHEMA_ESCALATE,
    LOW_CONFIDENCE, CRITICAL, NO_LOCAL_MODEL, BUSY_FALLBACK, QUOTA_FALLBACK, OFFLINE_PERIOD
}
@Serializable enum class VegMark { PRESENT, ABSENT, UNCLEAR }
@Serializable enum class Seal { INTACT, DAMAGED, UNCLEAR }
@Serializable enum class Legibility { GOOD, POOR }
@Serializable enum class DefectClass { SEAL_LEAK, LABEL_MISPRINT, EXPIRY_MISSING, UNDERFILL, FOREIGN_MATTER, PACK_DAMAGE, OTHER }

@Serializable
data class Extracted(
    val batchCode: String? = null,
    val mfgDate: String? = null,
    val expDate: String? = null,
    val mrp: String? = null,
    val fssaiLicence: String? = null,
    val netQty: String? = null,
    val vegMark: VegMark = VegMark.UNCLEAR,
    val seal: Seal = Seal.UNCLEAR,
    val legibility: Legibility = Legibility.POOR,
    val confidence: Double,
)

@Serializable
data class Check(
    val id: String,
    val pass: Boolean,
    val evidence: String,
    val severity: CheckSeverity? = null,
)

@Serializable
data class Sku(
    val id: String,
    val name: String,
    val netQty: String,
    val minShelfLifeDays: Int,
    val requiredFields: List<String> = emptyList(),
)

@Serializable
data class ValidationResult(
    val checks: List<Check>,
    val verdict: Verdict,
    val severity: Severity,
)
