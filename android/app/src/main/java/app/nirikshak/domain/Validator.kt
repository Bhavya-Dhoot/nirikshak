package app.nirikshak.domain

import java.time.DateTimeException
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

object Validator {
    private val ymd = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""")
    private val ym = Regex("""^(\d{4})-(\d{1,2})$""")
    private val dmy = Regex("""^(\d{1,2})[/-](\d{1,2})[/-](\d{4})$""")
    private val my = Regex("""^(\d{1,2})/(\d{4})$""")
    private val ws = Regex("\\s+")
    private val fssaiRe = Regex("""^\d{14}$""")

    /** Parses per CONTRACT. Month-only: day 1 for mfg, last day of month for exp. */
    fun parseDate(s: String?, isExpiry: Boolean): LocalDate? {
        val t = s?.trim() ?: return null
        return try {
            ymd.matchEntire(t)?.let { m ->
                return LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            }
            dmy.matchEntire(t)?.let { m ->
                return LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
            }
            val monthOnly = ym.matchEntire(t)?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }
                ?: my.matchEntire(t)?.let { it.groupValues[2].toInt() to it.groupValues[1].toInt() }
            monthOnly?.let { (y, mo) ->
                val m = YearMonth.of(y, mo)
                if (isExpiry) m.atEndOfMonth() else m.atDay(1)
            }
        } catch (_: DateTimeException) {
            null
        }
    }

    fun normaliseQty(s: String): String =
        s.lowercase().replace(ws, "")
            .replace(Regex("(grams|gram|gms|gm)$"), "g")
            .replace(Regex("kgs$"), "kg")
            .replace(Regex("mls$"), "ml")

    fun validate(extracted: Extracted, sku: Sku, today: LocalDate): ValidationResult {
        val poor = extracted.legibility == Legibility.POOR
        val checks = mutableListOf<Check>()

        // fieldNull: failure is because the field is null -> REVIEW when legibility is POOR.
        fun add(id: String, pass: Boolean, evidence: String, sev: CheckSeverity, fieldNull: Boolean = false) {
            val s = when {
                pass -> null
                poor && fieldNull -> CheckSeverity.REVIEW
                else -> sev
            }
            checks += Check(id, pass, evidence, s)
        }

        val mfg = parseDate(extracted.mfgDate, isExpiry = false)
        val exp = parseDate(extracted.expDate, isExpiry = true)

        add("batch_present", extracted.batchCode != null,
            extracted.batchCode?.let { "read: $it" } ?: "batch code not found",
            CheckSeverity.MAJOR, fieldNull = extracted.batchCode == null)
        add("mfg_present", mfg != null,
            if (mfg != null) "MFG $mfg" else "MFG not readable: ${extracted.mfgDate ?: "null"}",
            CheckSeverity.MAJOR, fieldNull = extracted.mfgDate == null)
        add("exp_present", exp != null,
            if (exp != null) "EXP $exp" else "EXP not readable: ${extracted.expDate ?: "null"}",
            CheckSeverity.CRITICAL, fieldNull = extracted.expDate == null)
        if (mfg != null && exp != null) {
            add("exp_after_mfg", exp.isAfter(mfg), "EXP $exp vs MFG $mfg", CheckSeverity.CRITICAL)
        }
        if (exp != null) {
            add("not_expired", !exp.isBefore(today),
                if (exp.isBefore(today)) "EXP $exp is before today $today" else "EXP $exp is not before today $today",
                CheckSeverity.CRITICAL)
            val days = ChronoUnit.DAYS.between(today, exp)
            add("shelf_life", days >= sku.minShelfLifeDays,
                "$days days left, need ${sku.minShelfLifeDays}", CheckSeverity.MAJOR)
        }

        val fssai = extracted.fssaiLicence?.replace(" ", "")
        val fssaiOk = fssai != null && fssaiRe.matches(fssai)
        checks += Check(
            "fssai_format", fssaiOk,
            when {
                fssai == null -> "FSSAI licence not found"
                fssaiOk -> "read: $fssai (14 digits)"
                else -> "read: $fssai (${fssai.length} chars, need 14 digits)"
            },
            when {
                fssaiOk -> null
                fssai == null -> if (poor) CheckSeverity.REVIEW else CheckSeverity.CRITICAL
                else -> CheckSeverity.MAJOR
            },
        )

        add("mrp_present", extracted.mrp != null,
            extracted.mrp?.let { "read: $it" } ?: "MRP not found",
            CheckSeverity.MAJOR, fieldNull = extracted.mrp == null)

        val q = extracted.netQty
        val qtyOk = q != null && normaliseQty(q) == normaliseQty(sku.netQty)
        add("net_qty_match", qtyOk,
            if (q == null) "net quantity not found" else "read: $q, expected ${sku.netQty}",
            CheckSeverity.MAJOR, fieldNull = q == null)

        checks += Check(
            "veg_mark", extracted.vegMark == VegMark.PRESENT, "veg mark ${extracted.vegMark}",
            when (extracted.vegMark) {
                VegMark.PRESENT -> null
                VegMark.ABSENT -> CheckSeverity.MAJOR
                VegMark.UNCLEAR -> CheckSeverity.REVIEW
            },
        )
        checks += Check(
            "seal_intact", extracted.seal == Seal.INTACT, "seal ${extracted.seal}",
            when (extracted.seal) {
                Seal.INTACT -> null
                Seal.DAMAGED -> CheckSeverity.CRITICAL
                Seal.UNCLEAR -> CheckSeverity.REVIEW
            },
        )
        checks += Check(
            "legible", !poor, "legibility ${extracted.legibility}",
            if (poor) CheckSeverity.MINOR else null,
        )

        val failed = checks.filter { !it.pass }.mapNotNull { it.severity }
        val verdict = when {
            failed.any { it == CheckSeverity.CRITICAL || it == CheckSeverity.MAJOR } -> Verdict.FAIL
            failed.any { it == CheckSeverity.REVIEW } -> Verdict.NEEDS_REVIEW
            else -> Verdict.PASS
        }
        val severity = when {
            CheckSeverity.CRITICAL in failed -> Severity.CRITICAL
            CheckSeverity.MAJOR in failed -> Severity.MAJOR
            CheckSeverity.MINOR in failed -> Severity.MINOR
            else -> Severity.NONE
        }
        return ValidationResult(checks, verdict, severity)
    }
}
