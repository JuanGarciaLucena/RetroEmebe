package com.emebesoft.retroemebe.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.emebesoft.retroemebe.RetroEmebeApp
import com.emebesoft.retroemebe.data.RetroArchCores
import com.emebesoft.retroemebe.data.SystemOverride
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.parseExtensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val coreName = Regex("[A-Za-z0-9_.-]+")
private val extensionName = Regex("[a-z0-9]+")

internal class EditorViewModel(
    private val savedState: SavedStateHandle,
    private val repository: SystemRepository,
    private val retroArchCores: RetroArchCores,
) : ViewModel() {
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val _effects = Channel<EditorEffect>(Channel.BUFFERED)
    val effects: Flow<EditorEffect> = _effects.receiveAsFlow()

    fun onIntent(intent: EditorIntent) {
        when (intent) {
            is EditorIntent.Open -> open(intent.systemId)
            is EditorIntent.EditField -> setState { it.copy(editingField = intent.field) }
            is EditorIntent.SubmitField -> submitField(intent.value)
            EditorIntent.DismissField -> setState { it.copy(editingField = null) }
            EditorIntent.Save -> save()
            EditorIntent.ResetDefaults -> reset()
            EditorIntent.Close -> _effects.trySend(EditorEffect.Closed)
        }
    }

    private fun open(systemId: String) {
        val system = repository.systems.value.firstOrNull { it.id == systemId }
        if (system == null) {
            _effects.trySend(EditorEffect.Closed)
            return
        }
        setState {
            EditorState(
                systemId = system.id,
                folder = system.folder,
                name = system.name,
                core = system.core,
                extensions = system.extensions.joinToString(", "),
                customized = repository.override(system.id) != null,
                coreTyped = repository.override(system.id)?.core != null,
            )
        }
        viewModelScope.launch {
            val detected = withContext(Dispatchers.IO) {
                runCatching { retroArchCores.detect(listOf(system))[system.id] }.getOrNull()
            }
            setState { if (it.systemId == system.id) it.copy(detectedCore = detected) else it }
        }
    }

    private fun submitField(value: String) = setState { state ->
        val text = value.trim()
        val updated = when (state.editingField) {
            SystemField.NAME -> state.copy(name = text)
            SystemField.CORE -> state.copy(core = text)
            SystemField.EXTENSIONS -> state.copy(extensions = text)
            null -> state
        }
        updated.copy(editingField = null, error = null)
    }

    private fun save() {
        val current = _state.value
        val id = current.systemId ?: return
        val defaults = repository.defaults(id) ?: return
        val name = current.name.trim()
        val core = current.core.trim()
        val suffixes = parseExtensions(current.extensions)
        val error = when {
            name.isBlank() -> "Introduce el nombre del sistema."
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
        // Only what differs from the defaults is stored, so table updates still reach the rest.
        val override = SystemOverride(
            name = name.takeIf { it != defaults.name },
            core = core.takeIf { it != defaults.core },
            extensions = suffixes.takeIf { it != defaults.extensions },
        )
        if (repository.saveOverride(id, override.takeIf { it != SystemOverride() })) {
            _effects.trySend(EditorEffect.Saved(id))
        } else {
            setState { it.copy(error = "No se pudo guardar el sistema.") }
        }
    }

    private fun reset() {
        val id = _state.value.systemId ?: return
        if (repository.saveOverride(id, null)) {
            _effects.trySend(EditorEffect.Saved(id))
        } else {
            setState { it.copy(error = "No se pudieron restaurar los valores.") }
        }
    }

    private fun restore(): EditorState = EditorState(
        systemId = savedState.get<String>(KEY_ID),
        folder = savedState.get<String>(KEY_FOLDER).orEmpty(),
        name = savedState.get<String>(KEY_NAME).orEmpty(),
        core = savedState.get<String>(KEY_CORE).orEmpty(),
        extensions = savedState.get<String>(KEY_EXTENSIONS).orEmpty(),
        error = savedState.get<String>(KEY_ERROR),
        customized = savedState.get<Boolean>(KEY_CUSTOMIZED) == true,
    )

    /** Single entry point for state changes; also keeps the form across process death. */
    private fun setState(transform: (EditorState) -> EditorState) {
        _state.update(transform)
        val state = _state.value
        savedState[KEY_ID] = state.systemId
        savedState[KEY_FOLDER] = state.folder
        savedState[KEY_NAME] = state.name
        savedState[KEY_CORE] = state.core
        savedState[KEY_EXTENSIONS] = state.extensions
        savedState[KEY_ERROR] = state.error
        savedState[KEY_CUSTOMIZED] = state.customized
    }

    companion object {
        private const val KEY_ID = "editor.id"
        private const val KEY_FOLDER = "editor.folder"
        private const val KEY_NAME = "editor.name"
        private const val KEY_CORE = "editor.core"
        private const val KEY_EXTENSIONS = "editor.extensions"
        private const val KEY_ERROR = "editor.error"
        private const val KEY_CUSTOMIZED = "editor.customized"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RetroEmebeApp
                EditorViewModel(createSavedStateHandle(), app.container.systems, app.container.retroArchCores)
            }
        }
    }
}
