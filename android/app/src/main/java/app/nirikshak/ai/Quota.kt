package app.nirikshak.ai

import kotlin.math.ceil

/** Thrown for a Gemini free-tier quota (HTTP 429) hit; the message is already the short text for the UI. */
class QuotaException(val retryMs: Long) :
    Exception("Cloud quota reached (free tier). Try again in ${ceil(retryMs / 1000.0).toLong()} s.")

private const val DEFAULT_RETRY_MS = 30_000L
private const val MAX_DEPTH = 10
private val QUOTA_RE = Regex("""\b429\b|RESOURCE_EXHAUSTED|exceeded your current quota""", RegexOption.IGNORE_CASE)
private val RETRY_IN_RE = Regex("""retry in ([\d.]+)s""", RegexOption.IGNORE_CASE)
private val RETRY_DELAY_RE = Regex(""""retryDelay"\s*:\s*"(\d+)s"""")

/** Milliseconds Google asks us to wait, or null when the error (or any cause) is not a quota (429) error. */
fun quotaRetryMs(t: Throwable?): Long? {
    var cur = t
    var depth = 0
    while (cur != null && depth < MAX_DEPTH) {
        if (cur is QuotaException) return cur.retryMs
        val msg = cur.message
        if (msg != null && QUOTA_RE.containsMatchIn(msg)) {
            val secs = (RETRY_IN_RE.find(msg) ?: RETRY_DELAY_RE.find(msg))?.groupValues?.get(1)?.toDoubleOrNull()
            return if (secs != null) ceil(secs * 1000).toLong() else DEFAULT_RETRY_MS
        }
        cur = cur.cause
        depth++
    }
    return null
}

/** Short, human error text for the UI. */
fun friendlyAiError(t: Throwable): String {
    quotaRetryMs(t)?.let { return QuotaException(it).message!! }
    val msg = t.message ?: t.javaClass.simpleName
    return if (msg.length > 200) msg.take(200) + "…" else msg
}
