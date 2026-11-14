package com.emebesoft.retroemebe.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.RetroEmebeApp
import com.emebesoft.retroemebe.SystemPreset
import com.emebesoft.retroemebe.data.FolderBrowser
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.newSystemId
import com.emebesoft.retroemebe.parseExtensions
import com.emebesoft.retroemebe.presets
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

private val coreName = Regex("[A-Za-z0-9_.-]+")
private val extensionName = Regex("[a-z0-9]+")

internal class EditorViewModel(
    private val savedState: SavedStateHandle,
    private val repository: SystemRepository,
    private val folders: FolderBrowser,
) : ViewModel() {
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val _effects = Channel<EditorEffect>(Channel.BUFFERED)
    val effects: Flow<EditorEffect> = _effects.receiveAsFlow()

    private var browseJob: Job? = null

    init {
        // After process death the picker comes back on the same folder.
        _state.value.browser?.let { browse(it.path) }
    }

    fun onIntent(intent: EditorIntent) {
        when (intent) {
            is EditorIntent.Open -> open(intent.systemId)
            is EditorIntent.ApplyPreset -> applyPreset(intent.preset)
            is EditorIntent.EditField -> setState { it.copy(editingField = intent.field) }
            is EditorIntent.SubmitField -> submitField(intent.value)
            EditorIntent.DismissField -> setState { it.copy(editingField = null) }
            EditorIntent.Save -> save()
            EditorIntent.RequestDelete -> setState { it.copy(confirmDelete = true) }
            EditorIntent.ConfirmDelete -> delete()
            EditorIntent.DismissDelete -> setState { it.copy(confirmDelete = false) }
            EditorIntent.OpenBrowser -> browse(_state.value.folder.takeIf { it.isNotBlank() })
            is EditorIntent.BrowseTo -> browse(intent.path)
            is EditorIntent.ChooseFolder -> {
                browseJob?.cancel()
                setState { it.copy(folder = intent.path, error = null, browser = null) }
            }
            EditorIntent.Back -> {
                if (_state.value.browser != null) closeBrowser() else _effects.trySend(EditorEffect.Closed)
            }
            EditorIntent.Cancel -> _effects.trySend(EditorEffect.Closed)
        }
    }

    private fun open(systemId: String?) {
        browseJob?.cancel()
        val existing = systemId?.let { id -> repository.systems.value.firstOrNull { it.id == id } }
        setState {
            EditorState(
                existingId = existing?.id,
                existingName = existing?.name.orEmpty(),
                name = existing?.name.orEmpty(),
                folder = existing?.folder.orEmpty(),
                core = existing?.core.orEmpty(),
                extensions = existing?.extensions?.joinToString(", ").orEmpty(),
            )
        }
    }

    private fun applyPreset(preset: SystemPreset) = setState { state ->
        val keepFolder = state.folder.isNotBlank() && presets.none { it.suggestedFolder == state.folder }
        state.copy(
            name = preset.name,
            core = preset.core,
            extensions = preset.extensions,
            folder = if (keepFolder) state.folder else preset.suggestedFolder,
            error = null,
        )
    }

    private fun submitField(value: String) = setState { state ->
        val text = value.trim()
        val updated = when (state.editingField) {
            SystemField.NAME -> state.copy(name = text)
            SystemField.CORE -> state.copy(core = text)
            SystemField.EXTENSIONS -> state.copy(extensions = text)
            SystemField.FOLDER -> state.copy(folder = text)
            null -> state
        }
        updated.copy(editingField = null, error = null)
    }

    private fun save() {
        val current = _state.value
        val suffixes = parseExtensions(current.extensions)
        val core = current.core.trim()
        val directory = current.folder.trim()
        val error = when {
            current.name.isBlank() -> "Introduce el nombre del sistema."
            !directory.startsWith('/') -> "Elige una carpeta o escribe una ruta que empiece por /."
            core.isEmpty() -> "Indica el núcleo instalado en RetroArch."
            !core.startsWith('/') && !core.matches(coreName) ->
                "Introduce el nombre corto del núcleo o la ruta absoluta de su archivo .so."
            suffixes.isEmpty() || suffixes.any { !it.matches(extensionName) } ->
                "Introduce extensiones válidas separadas por comas."
            else -> null
        }
        if (error != null) {
            setState { it.copy(error = error) }
            return
        }
        val system = GameSystem(
            id = current.existingId ?: newSystemId(),
            name = current.name.trim(),
            folder = directory,
            extensions = suffixes,
            core = core,
        )
        if (repository.upsert(system)) {
            _effects.trySend(EditorEffect.Saved(system.id))
        } else {
            setState { it.copy(error = "No se pudo guardar el sistema.") }
        }
    }

    private fun delete() {
        val id = _state.value.existingId
        setState { it.copy(confirmDelete = false) }
        if (id != null && repository.remove(id)) {
            _effects.trySend(EditorEffect.Deleted(id))
        } else {
            setState { it.copy(error = "No se pudo quitar el sistema.") }
        }
    }

    private fun browse(path: String?) {
        browseJob?.cancel()
        setState { it.copy(browser = FolderBrowserState(path = path)) }
        browseJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { if (path == null) folders.roots() else folders.list(File(path)) }
            }
            setState { state ->
                val browser = state.browser
                if (browser == null || browser.path != path) {
                    state
                } else {
                    state.copy(
                        browser = browser.copy(
                            folders = result.getOrDefault(emptyList()),
                            loading = false,
                            error = result.exceptionOrNull()?.localizedMessage,
                            canChoose = path != null && result.isSuccess,
                        ),
                    )
                }
            }
        }
    }

    private fun closeBrowser() {
        browseJob?.cancel()
        setState { it.copy(browser = null) }
    }

    private fun restore(): EditorState = EditorState(
        existingId = savedState.get<String>(KEY_ID),
        existingName = savedState.get<String>(KEY_EXISTING_NAME).orEmpty(),
        name = savedState.get<String>(KEY_NAME).orEmpty(),
        folder = savedState.get<String>(KEY_FOLDER).orEmpty(),
        core = savedState.get<String>(KEY_CORE).orEmpty(),
        extensions = savedState.get<String>(KEY_EXTENSIONS).orEmpty(),
        error = savedState.get<String>(KEY_ERROR),
        browser = if (savedState.get<Boolean>(KEY_BROWSING) == true) {
            FolderBrowserState(path = savedState.get<String>(KEY_PATH))
        } else null,
    )

    /** Single entry point for state changes; also keeps the form across process death. */
    private fun setState(transform: (EditorState) -> EditorState) {
        _state.update(transform)
        val state = _state.value
        savedState[KEY_ID] = state.existingId
        savedState[KEY_EXISTING_NAME] = state.existingName
        savedState[KEY_NAME] = state.name
        savedState[KEY_FOLDER] = state.folder
        savedState[KEY_CORE] = state.core
        savedState[KEY_EXTENSIONS] = state.extensions
        savedState[KEY_ERROR] = state.error
        savedState[KEY_BROWSING] = state.browser != null
        savedState[KEY_PATH] = state.browser?.path
    }

    companion object {
        private const val KEY_ID = "editor.id"
        private const val KEY_EXISTING_NAME = "editor.existingName"
        private const val KEY_NAME = "editor.name"
        private const val KEY_FOLDER = "editor.folder"
        private const val KEY_CORE = "editor.core"
        private const val KEY_EXTENSIONS = "editor.extensions"
        private const val KEY_ERROR = "editor.error"
        private const val KEY_BROWSING = "editor.browsing"
        private const val KEY_PATH = "editor.path"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RetroEmebeApp
                EditorViewModel(
                    savedState = createSavedStateHandle(),
                    repository = app.container.systems,
                    folders = app.container.folders,
                )
            }
        }
    }
}
