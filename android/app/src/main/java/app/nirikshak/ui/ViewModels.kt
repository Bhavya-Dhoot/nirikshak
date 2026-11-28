package app.nirikshak.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.nirikshak.data.AppGraph
import app.nirikshak.data.EvalRow
import app.nirikshak.data.InspectContext
import app.nirikshak.data.InspectStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface RunState {
    data object Idle : RunState
    data class Running(val stage: InspectStage) : RunState
    data class Done(val id: String) : RunState
    data class Failed(val message: String) : RunState
}

/** Activity-scoped: owns the inspection currently running so it survives navigation to the result screen. */
class AppViewModel(private val graph: AppGraph) : ViewModel() {
    private val _run = MutableStateFlow<RunState>(RunState.Idle)
    val run: StateFlow<RunState> = _run.asStateFlow()

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()
    fun setDarkTheme(v: Boolean) { _darkTheme.value = v }

    fun startInspect(image: Bitmap, ctx: InspectContext) {
        if (_run.value is RunState.Running) return
        _run.value = RunState.Running(InspectStage.PREPARING)
        viewModelScope.launch {
            try {
                val rec = graph.inspect(image, ctx) { _run.value = RunState.Running(it) }
                _run.value = RunState.Done(rec.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _run.value = RunState.Failed(e.message ?: "Inspection failed")
            }
        }
    }

    fun reset() { _run.value = RunState.Idle }
}

data class EvalPath(
    val running: Boolean = false, val done: Int = 0, val total: Int = 0,
    val rows: List<EvalRow>? = null, val error: String? = null,
)

class EvalViewModel(private val graph: AppGraph) : ViewModel() {
    private val _onDevice = MutableStateFlow(EvalPath())
    private val _cloud = MutableStateFlow(EvalPath())
    val onDevice: StateFlow<EvalPath> = _onDevice.asStateFlow()
    val cloud: StateFlow<EvalPath> = _cloud.asStateFlow()

    fun run(forceCloud: Boolean) {
        val flow = if (forceCloud) _cloud else _onDevice
        if (flow.value.running) return
        flow.value = EvalPath(running = true)
        viewModelScope.launch {
            try {
                val rows = graph.runEval(forceCloud) { d, t -> flow.value = EvalPath(running = true, done = d, total = t) }
                flow.value = EvalPath(done = rows.size, total = rows.size, rows = rows)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                flow.value = EvalPath(error = e.message ?: "Evaluation failed")
            }
        }
    }
}

class VmFactory(private val graph: AppGraph) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        AppViewModel::class.java -> AppViewModel(graph) as T
        EvalViewModel::class.java -> EvalViewModel(graph) as T
        else -> error("Unknown ViewModel $modelClass")
    }
}
