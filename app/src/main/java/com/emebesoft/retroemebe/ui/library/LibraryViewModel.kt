package com.emebesoft.retroemebe.ui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.emebesoft.retroemebe.Game
import com.emebesoft.retroemebe.RetroEmebeApp
import com.emebesoft.retroemebe.data.GameScanner
import com.emebesoft.retroemebe.data.RetroArchLauncher
import com.emebesoft.retroemebe.data.StorageAccess
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.scraper.ScraperStore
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

internal class LibraryViewModel(
    private val savedState: SavedStateHandle,
    private val repository: SystemRepository,
    private val scanner: GameScanner,
    private val scraperStore: ScraperStore,
    private val launcher: RetroArchLauncher,
    private val storage: StorageAccess,
) : ViewModel() {
    private val _state = MutableStateFlow(
        LibraryState(
            systems = repository.systems.value,
            activeId = savedState[KEY_ACTIVE],
            selectedPath = savedState[KEY_SELECTED],
            storageSupported = storage.supported,
            canRead = storage.canRead(),
        )
    )
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    private val _effects = Channel<LibraryEffect>(Channel.BUFFERED)
    val effects: Flow<LibraryEffect> = _effects.receiveAsFlow()

    private var scanJob: Job? = null
    private var metadataJob: Job? = null

    init {
        loadGames()
        viewModelScope.launch {
            repository.systems.collect { systems ->
                val before = _state.value.active
                setState { it.copy(systems = systems) }
                if (_state.value.active != before) loadGames()
            }
        }
    }

    fun onIntent(intent: LibraryIntent) {
        when (intent) {
            is LibraryIntent.SelectSystem -> selectSystem(intent.id)
            is LibraryIntent.SelectGame -> setState { state ->
                if (state.selectedPath == intent.path) state
                else state.copy(selectedPath = intent.path, actionError = null)
            }
            is LibraryIntent.Play -> play(intent.game)
            LibraryIntent.Refresh -> {
                setState { it.copy(canRead = storage.canRead(), actionError = null) }
                loadGames()
            }
            LibraryIntent.RequestStorage -> _effects.trySend(LibraryEffect.RequestStoragePermission)
            is LibraryIntent.StoragePermissionResult -> {
                setState { it.copy(canRead = intent.granted) }
                loadGames()
            }
            LibraryIntent.ScrapeFinished -> loadMetadata()
            is LibraryIntent.SystemSaved -> {
                setState { state ->
                    state.copy(
                        systems = repository.systems.value,
                        activeId = intent.id,
                        selectedPath = state.selectedPath.takeIf { state.active?.id == intent.id },
                        actionError = null,
                    )
                }
                loadGames()
            }
            is LibraryIntent.SystemDeleted -> {
                setState { state ->
                    val wasActive = state.active?.id == intent.id
                    val systems = repository.systems.value
                    state.copy(
                        systems = systems,
                        activeId = if (wasActive) systems.firstOrNull()?.id else state.activeId,
                        selectedPath = if (wasActive) null else state.selectedPath,
                        actionError = null,
                    )
                }
                loadGames()
            }
        }
    }

    private fun selectSystem(id: String) {
        if (_state.value.active?.id == id) return
        setState { it.copy(activeId = id, selectedPath = null, scanError = null, actionError = null) }
        loadGames()
    }

    private fun play(game: Game) {
        val system = _state.value.active ?: return
        setState { it.copy(selectedPath = game.file.path, actionError = null) }
        val error = launcher.launch(system, game)
        setState { it.copy(actionError = error) }
    }

    private fun loadGames() {
        scanJob?.cancel()
        metadataJob?.cancel()
        val current = _state.value
        val system = current.active
        if (system == null || !current.canRead) {
            setState { it.copy(games = emptyList(), metadata = emptyMap(), loading = false, scanError = null) }
            return
        }
        setState { it.copy(games = emptyList(), metadata = emptyMap(), loading = true, scanError = null) }
        scanJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { scanner.scan(system) } }
            val games = result.getOrDefault(emptyList())
            setState { state ->
                state.copy(
                    games = games,
                    loading = false,
                    scanError = result.exceptionOrNull()?.localizedMessage,
                    selectedPath = state.selectedPath?.takeIf { path -> games.any { it.file.path == path } },
                )
            }
            loadMetadata()
        }
    }

    private fun loadMetadata() {
        metadataJob?.cancel()
        val current = _state.value
        val system = current.active
        val games = current.games
        if (system == null || games.isEmpty()) {
            setState { it.copy(metadata = emptyMap()) }
            return
        }
        metadataJob = viewModelScope.launch {
            val metadata = withContext(Dispatchers.IO) { scraperStore.metadataFor(system, games) }
            setState { it.copy(metadata = metadata) }
        }
    }

    /** Single entry point for state changes; also keeps the selection across process death. */
    private fun setState(transform: (LibraryState) -> LibraryState) {
        _state.update(transform)
        val state = _state.value
        savedState[KEY_ACTIVE] = state.activeId
        savedState[KEY_SELECTED] = state.selectedPath
    }

    companion object {
        private const val KEY_ACTIVE = "activeId"
        private const val KEY_SELECTED = "selectedPath"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RetroEmebeApp
                val container = app.container
                LibraryViewModel(
                    savedState = createSavedStateHandle(),
                    repository = container.systems,
                    scanner = container.scanner,
                    scraperStore = container.scraperStore,
                    launcher = container.launcher,
                    storage = container.storage,
                )
            }
        }
    }
}
