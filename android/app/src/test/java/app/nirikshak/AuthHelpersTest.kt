package app.nirikshak

import app.nirikshak.data.AuthErrors
import app.nirikshak.data.AuthHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthHelpersTest {
    @Test fun emailValidation() {
        listOf("a@b.co", "first.last+tag@example.com", " x@y.org ").forEach { assertTrue(it, AuthHelpers.isValidEmail(it)) }
        listOf("", "a", "a@b", "a@@b.com", "a b@c.com", "@b.com", "a@b.c").forEach { assertFalse(it, AuthHelpers.isValidEmail(it)) }
    }

    @Test fun passwordAndCode() {
        assertFalse(AuthHelpers.isValidPassword("12345")); assertTrue(AuthHelpers.isValidPassword("123456"))
        assertTrue(AuthHelpers.isValidCode("123456")); assertFalse(AuthHelpers.isValidCode("12345")); assertFalse(AuthHelpers.isValidCode("12345a"))
    }

    @Test fun phoneNormalisation() {
        assertEquals("+919999900001", AuthHelpers.normalizePhone("+91", "99999 00001"))
        assertEquals("+919999900001", AuthHelpers.normalizePhone("+91", "99999-00001"))
        assertEquals("+919999900001", AuthHelpers.normalizePhone("", "09999900001"))
        assertEquals("+919999900001", AuthHelpers.normalizePhone("91", "(99999) 00001"))
        assertEquals("+14155550123", AuthHelpers.normalizePhone("+91", "+1 415 555 0123"))
        assertEquals("+14155550123", AuthHelpers.normalizePhone("+1", "415 555 0123"))
        assertNull(AuthHelpers.normalizePhone("+91", "99999"))          // too short
        assertNull(AuthHelpers.normalizePhone("+91", "999990000123"))   // too long
        assertNull(AuthHelpers.normalizePhone("+91", "5999900001"))     // Indian mobiles start 6-9
        assertNull(AuthHelpers.normalizePhone("+91", ""))
        assertNull(AuthHelpers.normalizePhone("+91", "abc"))
        assertNull(AuthHelpers.normalizePhone("+0", "9999900001"))
        assertNull(AuthHelpers.normalizePhone("+1", "+12"))
    }

    @Test fun errorMapping() {
        assertEquals("Wrong email or password.", AuthErrors.message("ERROR_WRONG_PASSWORD"))
        assertEquals("Wrong email or password.", AuthErrors.message("ERROR_INVALID_CREDENTIAL"))
        assertTrue(AuthErrors.message("ERROR_USER_NOT_FOUND").startsWith("No account"))
        assertTrue(AuthErrors.message("ERROR_EMAIL_ALREADY_IN_USE").contains("already has an account"))
        assertTrue(AuthErrors.message("ERROR_WEAK_PASSWORD").contains("weak"))
        assertTrue(AuthErrors.message("ERROR_INVALID_PHONE_NUMBER").contains("phone number"))
        assertTrue(AuthErrors.message("ERROR_INVALID_VERIFICATION_CODE").contains("code"))
        assertTrue(AuthErrors.message("ERROR_TOO_MANY_REQUESTS").startsWith("Too many"))
        assertTrue(AuthErrors.message(AuthErrors.NETWORK).startsWith("No network"))
        assertEquals("Sign-in failed. Try again.", AuthErrors.message(null))
        assertEquals("Sign-in failed. Try again.", AuthErrors.message("ERROR_SOMETHING_NEW"))
    }
}
