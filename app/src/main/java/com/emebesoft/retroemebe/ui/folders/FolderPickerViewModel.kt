package com.emebesoft.retroemebe.ui.folders

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.emebesoft.retroemebe.RetroEmebeApp
import com.emebesoft.retroemebe.data.FolderBrowser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal class FolderPickerViewModel(
    private val savedState: SavedStateHandle,
    private val folders: FolderBrowser,
) : ViewModel() {
    private val _state = MutableStateFlow(FolderPickerState(path = savedState.get<String>(KEY_PATH)))
    val state: StateFlow<FolderPickerState> = _state.asStateFlow()

    private val _effects = Channel<FolderPickerEffect>(Channel.BUFFERED)
    val effects: Flow<FolderPickerEffect> = _effects.receiveAsFlow()

    private var job: Job? = null

    init {
        // After process death the picker comes back on the same folder.
        if (savedState.get<Boolean>(KEY_OPEN) == true) browse(_state.value.path)
    }

    fun onIntent(intent: FolderPickerIntent) {
        when (intent) {
            is FolderPickerIntent.Open -> {
                savedState[KEY_OPEN] = true
                browse(intent.initialPath?.takeIf { it.isNotBlank() })
            }
            is FolderPickerIntent.BrowseTo -> browse(intent.path)
            is FolderPickerIntent.Choose -> finish(FolderPickerEffect.Chosen(intent.path))
            FolderPickerIntent.Back -> finish(FolderPickerEffect.Closed)
        }
    }

    private fun browse(path: String?) {
        job?.cancel()
        savedState[KEY_PATH] = path
        _state.value = FolderPickerState(path = path)
        job = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { if (path == null) folders.roots() else folders.list(File(path)) }
            }
            _state.update { state ->
                if (state.path != path) {
                    state
                } else {
                    state.copy(
                        folders = result.getOrDefault(emptyList()),
                        loading = false,
                        error = result.exceptionOrNull()?.localizedMessage,
                        canChoose = path != null && result.isSuccess,
                    )
                }
            }
        }
    }

    private fun finish(effect: FolderPickerEffect) {
        job?.cancel()
        savedState[KEY_OPEN] = false
        _effects.trySend(effect)
    }

    companion object {
        private const val KEY_OPEN = "folders.open"
        private const val KEY_PATH = "folders.path"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RetroEmebeApp
                FolderPickerViewModel(createSavedStateHandle(), app.container.folders)
            }
        }
    }
}
