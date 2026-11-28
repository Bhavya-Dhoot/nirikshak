package app.nirikshak.data

/** Pure helpers for the sign-in flow (JVM-testable). */
object AuthHelpers {
    private val EMAIL = Regex("^[A-Za-z0-9._%+'-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = EMAIL.matches(email.trim())

    const val MIN_PASSWORD = 6
    fun isValidPassword(p: String): Boolean = p.length >= MIN_PASSWORD

    /**
     * Normalises user input to E.164. [countryCode] like "+91" (default). A number typed with a leading "+" is taken
     * as complete. Returns null when the length is not plausible. India (+91) needs 10 digits starting 6-9.
     */
    fun normalizePhone(countryCode: String, number: String, defaultCountry: String = "+91"): String? {
        fun digits(s: String) = s.filter { it.isDigit() }
        val raw = number.trim()
        if (raw.startsWith("+")) {
            val d = digits(raw)
            return if (d.length in 8..15 && !d.startsWith("0")) "+$d" else null
        }
        val cc = digits(countryCode.ifBlank { defaultCountry })
        if (cc.isEmpty() || cc.length > 3 || cc.startsWith("0")) return null
        val national = digits(raw).trimStart('0')
        if (cc == "91") return if (national.length == 10 && national[0] in '6'..'9') "+91$national" else null
        return if (national.length in 6..14 && cc.length + national.length <= 15) "+$cc$national" else null
    }

    fun isValidCode(code: String) = code.length == 6 && code.all { it.isDigit() }
}

object AuthErrors {
    const val NETWORK = "ERROR_NETWORK_REQUEST_FAILED"

    /** Maps a Firebase Auth error code string to a short message. [code] null means unknown. */
    fun message(code: String?): String = when (code) {
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS" -> "Wrong email or password."
        "ERROR_USER_NOT_FOUND" -> "No account with that email. Create one instead."
        "ERROR_EMAIL_ALREADY_IN_USE" -> "That email already has an account. Sign in instead."
        "ERROR_WEAK_PASSWORD" -> "Password is too weak. Use at least 6 characters."
        "ERROR_INVALID_EMAIL" -> "Enter a valid email address."
        "ERROR_INVALID_PHONE_NUMBER" -> "That phone number is not valid."
        "ERROR_INVALID_VERIFICATION_CODE" -> "That code is not correct."
        "ERROR_SESSION_EXPIRED", "ERROR_CODE_EXPIRED" -> "The code has expired. Request a new one."
        "ERROR_TOO_MANY_REQUESTS", "ERROR_QUOTA_EXCEEDED" -> "Too many attempts. Wait a few minutes and try again."
        "ERROR_USER_DISABLED" -> "This account has been disabled."
        "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> "An account already exists with a different sign-in method."
        NETWORK -> "No network. Sign-in needs a connection."
        else -> "Sign-in failed. Try again."
    }
}
