package app.nirikshak.ui

import app.nirikshak.data.EvalRow
import kotlin.math.ceil

data class EvalSummary(
    val rows: Int, val fieldAccuracy: Double?, val verdictAccuracy: Double?, val medianMs: Long?, val p90Ms: Long?,
) {
    companion object {
        /** P90 uses the nearest-rank method. Rows with an error are excluded from latency but count as wrong verdicts. */
        fun of(rows: List<EvalRow>): EvalSummary {
            if (rows.isEmpty()) return EvalSummary(0, null, null, null, null)
            val fTotal = rows.sumOf { it.fieldsTotal }
            val fieldAcc = if (fTotal == 0) null else rows.sumOf { it.fieldsCorrect }.toDouble() / fTotal
            val verdictAcc = rows.count { it.verdict == it.expectedVerdict }.toDouble() / rows.size
            val lat = rows.filter { it.error == null }.map { it.latencyMs }.sorted()
            return EvalSummary(rows.size, fieldAcc, verdictAcc, percentile(lat, 50), percentile(lat, 90))
        }

        private fun percentile(sorted: List<Long>, p: Int): Long? {
            if (sorted.isEmpty()) return null
            val rank = ceil(p / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
            return sorted[rank - 1]
        }
    }
}
