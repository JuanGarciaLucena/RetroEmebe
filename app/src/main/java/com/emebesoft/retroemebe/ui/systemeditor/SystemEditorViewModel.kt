package com.emebesoft.retroemebe.ui.systemeditor

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emebesoft.retroemebe.data.retroarch.RetroArchCores
import com.emebesoft.retroemebe.data.SystemOverride
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.di.IoDispatcher
import com.emebesoft.retroemebe.model.parseExtensions
import kotlinx.coroutines.CoroutineDispatcher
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

@HiltViewModel
internal class SystemEditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: SystemRepository,
    private val retroArchCores: RetroArchCores,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<SystemEditorState> = _state.asStateFlow()

    private val _effects = Channel<SystemEditorEffect>(Channel.BUFFERED)
    val effects: Flow<SystemEditorEffect> = _effects.receiveAsFlow()

    fun onIntent(intent: SystemEditorIntent) {
        when (intent) {
            is SystemEditorIntent.Open -> open(intent.systemId)
            is SystemEditorIntent.EditField -> setState { it.copy(editingField = intent.field) }
            is SystemEditorIntent.SubmitField -> submitField(intent.value)
            SystemEditorIntent.DismissField -> setState { it.copy(editingField = null) }
            SystemEditorIntent.Save -> save()
            SystemEditorIntent.ResetDefaults -> reset()
            SystemEditorIntent.Close -> _effects.trySend(SystemEditorEffect.Closed)
        }
    }

    private fun open(systemId: String) {
        val system = repository.systems.value.firstOrNull { it.id == systemId }
        if (system == null) {
            _effects.trySend(SystemEditorEffect.Closed)
            return
        }
        setState {
            SystemEditorState(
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
            val detected = withContext(io) {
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
            name.isBlank() -> R.string.system_editor_error_name
            core.isEmpty() -> R.string.system_editor_error_core_missing
            !core.startsWith('/') && !core.matches(coreName) ->
                R.string.system_editor_error_core_invalid
            suffixes.isEmpty() || suffixes.any { !it.matches(extensionName) } ->
                R.string.system_editor_error_extensions
            else -> null
        }
        if (error != null) {
            setState { it.copy(error = UiText.res(error)) }
            return
        }
        // Only what differs from the defaults is stored, so table updates still reach the rest.
        val override = SystemOverride(
            name = name.takeIf { it != defaults.name },
            core = core.takeIf { it != defaults.core },
            extensions = suffixes.takeIf { it != defaults.extensions },
        )
        if (repository.saveOverride(id, override.takeIf { it != SystemOverride() })) {
            _effects.trySend(SystemEditorEffect.Saved(id))
        } else {
            setState { it.copy(error = UiText.res(R.string.system_editor_error_save)) }
        }
    }

    private fun reset() {
        val id = _state.value.systemId ?: return
        if (repository.saveOverride(id, null)) {
            _effects.trySend(SystemEditorEffect.Saved(id))
        } else {
            setState { it.copy(error = UiText.res(R.string.system_editor_error_reset)) }
        }
    }

    private fun restore(): SystemEditorState = SystemEditorState(
        systemId = savedState.get<String>(KEY_ID),
        folder = savedState.get<String>(KEY_FOLDER).orEmpty(),
        name = savedState.get<String>(KEY_NAME).orEmpty(),
        core = savedState.get<String>(KEY_CORE).orEmpty(),
        extensions = savedState.get<String>(KEY_EXTENSIONS).orEmpty(),
        // Kept as the id of its text: a UiText cannot go in a SavedStateHandle; all the editor's errors are plain texts.
        error = (savedState.get<Any>(KEY_ERROR) as? Int)?.let { UiText.res(it) },
        customized = savedState.get<Boolean>(KEY_CUSTOMIZED) == true,
    )

    /** Single entry point for state changes; also keeps the form across process death. */
    private fun setState(transform: (SystemEditorState) -> SystemEditorState) {
        _state.update(transform)
        val state = _state.value
        savedState[KEY_ID] = state.systemId
        savedState[KEY_FOLDER] = state.folder
        savedState[KEY_NAME] = state.name
        savedState[KEY_CORE] = state.core
        savedState[KEY_EXTENSIONS] = state.extensions
        savedState[KEY_ERROR] = (state.error as? UiText.Res)?.id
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
    }
}
