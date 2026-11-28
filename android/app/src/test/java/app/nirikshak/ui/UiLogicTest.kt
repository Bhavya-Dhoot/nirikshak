package app.nirikshak.ui

import app.nirikshak.data.EvalRow
import app.nirikshak.data.ModelState
import app.nirikshak.domain.InferenceSource
import app.nirikshak.domain.Verdict
import app.nirikshak.ui.components.sourceChipSpec
import app.nirikshak.ui.theme.NkColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UiLogicTest {
    @Test fun chipOnDeviceUsesReportedModel() {
        val c = sourceChipSpec(InferenceSource.ON_DEVICE, "nano-x", ModelState.AVAILABLE)
        assertEquals("On-device · nano-x", c.text)
        assertEquals(NkColors.OnDevice, c.color)
    }

    @Test fun chipCloudWithLocalModel() {
        val c = sourceChipSpec(InferenceSource.IN_CLOUD, "gemini-x", ModelState.AVAILABLE)
        assertEquals("Cloud · gemini-x", c.text)
        assertEquals(NkColors.Cloud, c.color)
    }

    @Test fun chipCloudWithoutLocalModel() {
        for (s in listOf(ModelState.UNAVAILABLE, ModelState.DOWNLOADABLE, ModelState.DOWNLOADING, ModelState.CHECKING)) {
            val c = sourceChipSpec(InferenceSource.IN_CLOUD, "gemini-x", s)
            assertEquals("Cloud (no local model)", c.text)
            assertEquals(NkColors.CloudNoLocal, c.color)
        }
    }

    @Test fun chipQueued() {
        val c = sourceChipSpec(InferenceSource.NONE, "", ModelState.AVAILABLE, hasQueuedJob = true)
        assertEquals("Queued for cloud", c.text)
        assertEquals(NkColors.Queued, c.color)
    }

    private fun row(v: Verdict?, ok: Int, ms: Long, err: String? = null) = EvalRow(
        "f", "s", Verdict.PASS, null, v, emptyList(), ok, 8, InferenceSource.ON_DEVICE, "m", ms, err,
    )

    @Test fun evalSummary() {
        val rows = listOf(
            row(Verdict.PASS, 8, 100), row(Verdict.PASS, 8, 200), row(Verdict.FAIL, 6, 300), row(Verdict.PASS, 8, 400),
            row(null, 0, 0, "boom"),
        )
        val s = EvalSummary.of(rows)
        assertEquals(5, s.rows)
        assertEquals(30.0 / 40.0, s.fieldAccuracy!!, 1e-9)
        assertEquals(3.0 / 5.0, s.verdictAccuracy!!, 1e-9)
        assertEquals(200L, s.medianMs)
        assertEquals(400L, s.p90Ms)
    }

    @Test fun evalSummaryEmpty() {
        val s = EvalSummary.of(emptyList())
        assertNull(s.medianMs)
        assertNull(s.fieldAccuracy)
    }
}
