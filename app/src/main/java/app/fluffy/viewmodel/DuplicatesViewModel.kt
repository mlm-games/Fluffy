package app.fluffy.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.fluffy.io.SafIo
import app.fluffy.util.DuplicateScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DuplicatesState(
    val scope: Uri? = null,
    val isScanning: Boolean = false,
    val result: DuplicateScanner.ScanResult? = null,
    val selected: Set<Uri> = emptySet()
)

class DuplicatesViewModel(
    private val io: SafIo
) : ViewModel() {

    private val _state = MutableStateFlow(DuplicatesState())
    val state: StateFlow<DuplicatesState> = _state.asStateFlow()

    private var job: Job? = null

    fun setScope(uri: Uri) {
        if (_state.value.scope == uri) return
        job?.cancel()
        _state.value = DuplicatesState(scope = uri)
        scan(uri)
    }

    private fun scan(uri: Uri) {
        job?.cancel()
        _state.update { it.copy(isScanning = true, result = null, selected = emptySet()) }
        job = viewModelScope.launch {
            val result = DuplicateScanner.scan(uri, io)
            _state.update { it.copy(isScanning = false, result = result) }
        }
    }

    fun rescan() {
        _state.value.scope?.let(::scan)
    }

    fun cancel() {
        job?.cancel()
        _state.update { it.copy(isScanning = false) }
    }

    fun clear() {
        job?.cancel()
        _state.value = DuplicatesState()
    }

    fun toggle(uri: Uri) {
        _state.update { state ->
            val selected = if (uri in state.selected) state.selected - uri else state.selected + uri
            state.copy(selected = selected)
        }
    }

    fun verifiedForDeletion(io: app.fluffy.io.SafIo): List<android.net.Uri> {
        val state = _state.value
        val selected = state.selected
        return state.result?.groups.orEmpty()
            .filter { group -> group.files.any { it in selected } }
            .filter { group -> DuplicateScanner.verifyGroup(group, io) }
            .flatMap { group ->
                val picked = group.files.filter { it in selected }
                if (picked.size == group.files.size) picked.drop(1) else picked
            }
    }

    fun clearSelection() {
        _state.update { it.copy(selected = emptySet()) }
    }

    fun keepFirst(group: DuplicateScanner.DuplicateGroup) {
        _state.update { state -> state.copy(selected = state.selected + group.files.drop(1)) }
    }
}
