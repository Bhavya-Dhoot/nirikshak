package app.nirikshak.ai

import app.nirikshak.data.ModelState
import app.nirikshak.data.ModelStatus
import com.google.firebase.ai.DownloadStatus
import com.google.firebase.ai.OnDeviceExtension
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** SDK status (a plain class, not an enum) to the contract's ModelState. Unknown -> UNAVAILABLE. */
@OptIn(PublicPreviewAPI::class)
internal fun mapModelStatus(s: OnDeviceModelStatus?): ModelState = when (s) {
    OnDeviceModelStatus.AVAILABLE -> ModelState.AVAILABLE
    OnDeviceModelStatus.DOWNLOADING -> ModelState.DOWNLOADING
    OnDeviceModelStatus.DOWNLOADABLE -> ModelState.DOWNLOADABLE
    else -> ModelState.UNAVAILABLE
}

/**
 * One API path only: `model.onDeviceExtension` (com.google.firebase.ai.*), the one used by the official sample. It is
 * per model instance, so it follows the configured model category. Devices without AICore (the Redmi test phone) end
 * in UNAVAILABLE, which is a normal state: the router then runs everything in the cloud.
 */
@OptIn(PublicPreviewAPI::class)
class ModelLifecycle(private val extension: () -> OnDeviceExtension?) {
    private val _state = MutableStateFlow(ModelStatus(ModelState.CHECKING))
    val state: StateFlow<ModelStatus> = _state.asStateFlow()

    suspend fun check() {
        val ext = extension()
        if (ext == null) {
            _state.value = ModelStatus(ModelState.UNAVAILABLE, error = "On-device runtime not present")
            return
        }
        val prevWarm = _state.value.warmedUp
        _state.value = ModelStatus(ModelState.CHECKING)
        try {
            val st = mapModelStatus(ext.checkStatus())
            val name = if (st == ModelState.AVAILABLE) {
                try { ext.getModelName() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            } else null
            _state.value = ModelStatus(st, baseModelName = name, warmedUp = prevWarm && st == ModelState.AVAILABLE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = ModelStatus(ModelState.UNAVAILABLE, error = e.message ?: e.javaClass.simpleName)
        }
    }

    suspend fun download() {
        val ext = extension() ?: return
        var total = 0L
        _state.value = ModelStatus(ModelState.DOWNLOADING, progress = 0f)
        try {
            ext.download().collect { s ->
                when (s) {
                    is DownloadStatus.DownloadStarted -> total = s.bytesToDownload
                    is DownloadStatus.DownloadInProgress -> {
                        val p = if (total > 0) (s.totalBytesDownloaded.toFloat() / total).coerceIn(0f, 1f) else null
                        _state.value = ModelStatus(ModelState.DOWNLOADING, progress = p)
                    }
                    is DownloadStatus.DownloadFailed -> {
                        _state.value = ModelStatus(ModelState.DOWNLOADABLE, error = s.exception.message ?: "Download failed")
                    }
                    else -> Unit // DownloadCompleted: re-checked below
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = ModelStatus(ModelState.DOWNLOADABLE, error = e.message ?: "Download failed")
            return
        }
        if (_state.value.error == null) check()
    }

    suspend fun warmUp() {
        val ext = extension() ?: return
        if (_state.value.state != ModelState.AVAILABLE) return
        try {
            ext.warmUp()
            _state.value = _state.value.copy(warmedUp = true, error = null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(error = e.message ?: "Warm-up failed")
        }
    }
}
