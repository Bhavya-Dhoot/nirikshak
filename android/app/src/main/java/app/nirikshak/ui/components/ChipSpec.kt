package app.nirikshak.ui.components

import androidx.compose.ui.graphics.Color
import app.nirikshak.data.ModelState
import app.nirikshak.data.InspectionRecord
import app.nirikshak.data.SecondOpinion
import app.nirikshak.domain.InferenceSource
import app.nirikshak.ui.theme.NkColors

data class ChipSpec(val text: String, val color: Color)

/** True only when an on-device model is ready to use. */
fun localModelPresent(state: ModelState): Boolean = state == ModelState.AVAILABLE

/**
 * docs/CONTRACT.md "UI contract" table. Text and colour come only from the stored inferenceSource, the stored
 * model string and the current local-model state.
 */
fun sourceChipSpec(
    source: InferenceSource,
    model: String,
    modelState: ModelState,
    hasQueuedJob: Boolean = false,
): ChipSpec = when (source) {
    InferenceSource.ON_DEVICE ->
        ChipSpec("On-device · " + model.ifBlank { "model not reported" }, NkColors.OnDevice)
    InferenceSource.IN_CLOUD ->
        if (localModelPresent(modelState)) ChipSpec("Cloud · " + model.ifBlank { "model not reported" }, NkColors.Cloud)
        else ChipSpec("Cloud (no local model)", NkColors.CloudNoLocal)
    InferenceSource.NONE ->
        if (hasQueuedJob) ChipSpec("Queued for cloud", NkColors.Queued)
        else ChipSpec("Not run", NkColors.CloudNoLocal)
}

fun hasQueuedJob(so: SecondOpinion?): Boolean = so != null && (so.status == "queued" || so.status == "running")

/**
 * What the chip for an inspection should show. A record that did not run on this device (source NONE) but whose
 * deferred cloud read has finished is shown as the cloud result, using the cloud model recorded on the job.
 */
data class DisplaySource(val source: InferenceSource, val model: String, val queued: Boolean)

fun displaySource(r: InspectionRecord): DisplaySource {
    val so = r.secondOpinion
    return if (r.inferenceSource == InferenceSource.NONE && so?.status == "done")
        DisplaySource(InferenceSource.IN_CLOUD, so.model.orEmpty(), false)
    else DisplaySource(r.inferenceSource, r.model, hasQueuedJob(so))
}
