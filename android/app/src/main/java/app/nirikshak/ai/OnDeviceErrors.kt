package app.nirikshak.ai

import com.google.mlkit.genai.common.GenAiException

/** What an on-device failure means for routing (docs/ROUTING.md "On-device error handling"). */
enum class OnDeviceFailure { BUSY, QUOTA_EXCEEDED, BACKGROUND_BLOCKED, NOT_AVAILABLE, INVALID_REQUEST, STRUCTURED_OUTPUT, OTHER }

/**
 * The Firebase SDK wraps ML Kit's GenAiException (BUSY, quota, background-blocked ...) as a generic
 * FirebaseAIOnDeviceUnknownException, so the int code is found by walking the cause chain (research section 6).
 * SDK-free on purpose: wrapper classes are recognised by simple name.
 */
object OnDeviceErrors {
    const val CODE_NOT_AVAILABLE = 8
    const val CODE_BUSY = 9
    const val CODE_REQUEST_TOO_LARGE = 12
    const val CODE_QUOTA = 27
    const val CODE_BACKGROUND_BLOCKED = 30
    const val CODE_NEEDS_SYSTEM_UPDATE = 604
    const val CODE_REQUEST_TOO_SMALL = -100
    const val CODE_AICORE_INCOMPATIBLE = -101
    const val CODE_INVALID_INPUT_IMAGE = -102

    private const val MAX_DEPTH = 10

    fun errorCodeOf(t: Throwable?): Int? {
        var cur = t
        var depth = 0
        while (cur != null && depth < MAX_DEPTH) {
            if (cur is GenAiException) return cur.errorCode
            cur = cur.cause
            depth++
        }
        return null
    }

    fun classifyCode(code: Int): OnDeviceFailure = when (code) {
        CODE_BUSY -> OnDeviceFailure.BUSY
        CODE_QUOTA -> OnDeviceFailure.QUOTA_EXCEEDED
        CODE_BACKGROUND_BLOCKED -> OnDeviceFailure.BACKGROUND_BLOCKED
        CODE_NOT_AVAILABLE, CODE_AICORE_INCOMPATIBLE, CODE_NEEDS_SYSTEM_UPDATE -> OnDeviceFailure.NOT_AVAILABLE
        CODE_INVALID_INPUT_IMAGE, CODE_REQUEST_TOO_SMALL, CODE_REQUEST_TOO_LARGE -> OnDeviceFailure.INVALID_REQUEST
        -104, -105, -106 -> OnDeviceFailure.STRUCTURED_OUTPUT
        else -> OnDeviceFailure.OTHER
    }

    fun classify(t: Throwable): OnDeviceFailure {
        errorCodeOf(t)?.let { return classifyCode(it) }
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < MAX_DEPTH) {
            when (cur.javaClass.simpleName) {
                "FirebaseAIOnDeviceNotAvailableException" -> return OnDeviceFailure.NOT_AVAILABLE
                "FirebaseAIOnDeviceInvalidRequestException" -> return OnDeviceFailure.INVALID_REQUEST
            }
            cur = cur.cause
            depth++
        }
        return OnDeviceFailure.OTHER
    }

    /** Failures where retrying the structured path as plain text cannot help; the caller must route instead. */
    fun isRoutingFailure(f: OnDeviceFailure): Boolean =
        f == OnDeviceFailure.BUSY || f == OnDeviceFailure.QUOTA_EXCEEDED ||
            f == OnDeviceFailure.BACKGROUND_BLOCKED || f == OnDeviceFailure.NOT_AVAILABLE ||
            f == OnDeviceFailure.INVALID_REQUEST

    val BUSY_BACKOFF_MS: List<Long> = listOf(250L, 500L, 1000L)
}
