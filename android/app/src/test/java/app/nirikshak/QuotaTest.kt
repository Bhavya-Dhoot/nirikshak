package app.nirikshak

import app.nirikshak.ai.QuotaException
import app.nirikshak.ai.friendlyAiError
import app.nirikshak.ai.quotaRetryMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuotaTest {
    @Test fun readsTheRetryDelayFromA429() {
        assertEquals(44898L, quotaRetryMs(RuntimeException("[429 ] You exceeded your current quota ... Please retry in 44.897256319s.")))
        assertEquals(31000L, quotaRetryMs(RuntimeException("429 {\"retryDelay\":\"31s\"}")))
    }

    @Test fun defaultsTo30sWhenNoDelayIsGiven() {
        assertEquals(30_000L, quotaRetryMs(RuntimeException("RESOURCE_EXHAUSTED")))
    }

    @Test fun walksTheCauseChain() {
        assertEquals(10_000L, quotaRetryMs(RuntimeException("wrapper", RuntimeException("429 retry in 10s"))))
    }

    @Test fun ignoresOtherErrors() {
        assertNull(quotaRetryMs(RuntimeException("[403 ] permission denied")))
        assertNull(quotaRetryMs(RuntimeException("took 4290 ms")))
    }

    @Test fun shortensMessages() {
        assertEquals("Cloud quota reached (free tier). Try again in 10 s.", friendlyAiError(RuntimeException("429 ... retry in 9.2s")))
        assertEquals("boom", friendlyAiError(RuntimeException("boom")))
        assertEquals(201, friendlyAiError(RuntimeException("x".repeat(500))).length)
    }

    @Test fun quotaExceptionRoundTrips() {
        val e = QuotaException(44_898)
        assertEquals(44_898L, quotaRetryMs(e))
        assertEquals("Cloud quota reached (free tier). Try again in 45 s.", e.message)
        assertEquals(e.message, friendlyAiError(e))
    }
}
