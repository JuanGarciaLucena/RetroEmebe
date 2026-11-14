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
import com.emebesoft.retroemebe.data.DeviceSettings
import com.emebesoft.retroemebe.data.GameScanner
import com.emebesoft.retroemebe.data.RetroArchLauncher
import com.emebesoft.retroemebe.data.RetroArchCores
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.data.StorageAccess
import com.emebesoft.retroemebe.data.SystemInfoRepository
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.scraper.GameMetadata
import com.emebesoft.retroemebe.scraper.ScrapeManager
import com.emebesoft.retroemebe.scraper.ScrapeTask
import com.emebesoft.retroemebe.scraper.ScraperStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

internal class LibraryViewModel(
    private val savedState: SavedStateHandle,
    private val repository: SystemRepository,
    private val scanner: GameScanner,
    private val scraperStore: ScraperStore,
    private val launcher: RetroArchLauncher,
    private val storage: StorageAccess,
    private val scrapeManager: ScrapeManager,
    private val deviceSettings: DeviceSettings,
    private val systemInfo: SystemInfoRepository,
    private val retroArchCores: RetroArchCores,
) : ViewModel() {
    private val _state = MutableStateFlow(
        LibraryState(
            rootFolder = repository.rootFolder.value,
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

    private var analyzeJob: Job? = null
    private var scanJob: Job? = null
    private var metadataJob: Job? = null
    private var infoJob: Job? = null

    init {
        // The folder is only analysed on demand (Refresh or a new ROM folder); here the last result is used.
        loadGames()
        observeScrape()
        viewModelScope.launch {
            repository.systems.collect { systems ->
                val before = _state.value.active
                setState { it.copy(systems = systems) }
                if (_state.value.active != before) loadGames()
                loadSystemInfo(systems)
            }
        }
        viewModelScope.launch {
            repository.rootFolder.collect { root -> setState { it.copy(rootFolder = root) } }
        }
    }

    private fun observeScrape() {
        viewModelScope.launch {
            var previous: ScrapeTask? = null
            scrapeManager.task.collect { task ->
                setState { it.copy(scrape = task) }
                // A scan that ends while the library is visible brings its new covers and titles.
                val ended = previous?.isActive == true && task?.isActive != true
                if (ended && previous?.systemId == _state.value.active?.id) loadMetadata()
                previous = task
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
                setState { it.copy(canRead = storage.canRead(), actionError = null, settingsOpen = false) }
                analyze()
            }
            LibraryIntent.OpenSettings -> setState { it.copy(settingsOpen = true, settingsError = null) }
            LibraryIntent.CloseSettings -> setState { it.copy(settingsOpen = false) }
            LibraryIntent.OpenDeviceSettings -> {
                val error = deviceSettings.open()
                // On failure the menu stays open to show why.
                setState { it.copy(settingsOpen = error != null, settingsError = error) }
            }
            LibraryIntent.ReloadGames -> {
                setState { it.copy(actionError = null) }
                loadGames()
            }
            LibraryIntent.RequestStorage -> _effects.trySend(LibraryEffect.RequestStoragePermission)
            is LibraryIntent.StoragePermissionResult -> {
                setState { it.copy(canRead = intent.granted) }
                loadGames()
            }
            LibraryIntent.ScrapeFinished -> loadMetadata()
            is LibraryIntent.SetRootFolder -> {
                if (repository.setRootFolder(intent.path)) {
                    setState {
                        it.copy(
                            rootFolder = repository.rootFolder.value,
                            systems = repository.systems.value,
                            activeId = null,
                            selectedPath = null,
                            actionError = null,
                        )
                    }
                    analyze()
                } else {
                    setState { it.copy(actionError = "No se pudo guardar la carpeta de ROMs.") }
                }
            }
            is LibraryIntent.SystemSaved -> {
                setState {
                    it.copy(systems = repository.systems.value, activeId = intent.id, actionError = null)
                }
                loadGames()
            }
        }
    }

    /** Shows what is on disk at once, then downloads what is missing, one system at a time. */
    private fun loadSystemInfo(systems: List<GameSystem>) {
        infoJob?.cancel()
        infoJob = viewModelScope.launch {
            val keys = systems.map { it.id }
            val cached = withContext(Dispatchers.IO) {
                keys.mapNotNull { key -> systemInfo.cached(key)?.let { key to it } }.toMap()
            }
            setState { it.copy(systemInfo = it.systemInfo + cached) }
            for (key in keys) {
                if (key in _state.value.systemInfo) continue
                val known = repository.defaults(key) ?: continue
                // Without network, or if Wikipedia fails, the system just shows its basic data.
                val info = withContext(Dispatchers.IO) { runCatching { systemInfo.fetch(known) }.getOrNull() }
                if (info != null) setState { it.copy(systemInfo = it.systemInfo + (key to info)) }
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
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) { launcher.launch(system, game, coreFor(system)) }
            setState { it.copy(actionError = error) }
        }
    }

    /**
     * A core typed in the editor always wins. Otherwise, the core RetroArch used the last time a
     * game of this system was opened from its menu, and the table's default if there is none.
     */
    private fun coreFor(system: GameSystem): String {
        if (repository.override(system.id)?.core != null) return system.core
        val detected = runCatching { retroArchCores.detect(listOf(system))[system.id] }.getOrNull()
        return detected ?: system.core
    }

    /** Detects the systems with games in the ROM folder, then reloads the active one. */
    private fun analyze() {
        analyzeJob?.cancel()
        if (!_state.value.canRead || repository.rootFolder.value == null) {
            loadGames()
            return
        }
        setState { it.copy(analyzing = true, analysisError = null) }
        analyzeJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val context = coroutineContext
                runCatching { repository.analyze { context.ensureActive() } }
            }
            setState {
                it.copy(
                    analyzing = false,
                    systems = repository.systems.value,
                    analysisError = result.exceptionOrNull()?.localizedMessage,
                )
            }
            loadGames()
        }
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
            // Metadata is read before showing the list so it appears once, already in its final order.
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val games = scanner.scan(system)
                    val metadata = scraperStore.metadataFor(system, games)
                    sortByTitle(games, metadata) to metadata
                }
            }
            val (games, metadata) = result.getOrDefault(emptyList<Game>() to emptyMap<String, GameMetadata>())
            setState { state ->
                state.copy(
                    games = games,
                    metadata = metadata,
                    loading = false,
                    scanError = result.exceptionOrNull()?.localizedMessage,
                    selectedPath = state.selectedPath?.takeIf { path -> games.any { it.file.path == path } },
                )
            }
        }
    }

    /** Reloads titles and covers after scraping, keeping the list in alphabetical order. */
    private fun loadMetadata() {
        metadataJob?.cancel()
        val current = _state.value
        val system = current.active
        val games = current.games
        if (system == null || games.isEmpty()) return
        metadataJob = viewModelScope.launch {
            val (sorted, metadata) = withContext(Dispatchers.IO) {
                val metadata = scraperStore.metadataFor(system, games)
                sortByTitle(games, metadata) to metadata
            }
            setState { if (it.games == games) it.copy(games = sorted, metadata = metadata) else it }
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
                    scrapeManager = container.scrapeManager,
                    deviceSettings = container.deviceSettings,
                    systemInfo = container.systemInfo,
                    retroArchCores = container.retroArchCores,
                )
            }
        }
    }
}

/**
 * Alphabetical order by the title on screen (the scraped one when there is one),
 * ignoring case and accents. Collator is not thread-safe, so each call makes its own.
 */
private fun sortByTitle(games: List<Game>, metadata: Map<String, GameMetadata>): List<Game> {
    val collator = Collator.getInstance(Locale.forLanguageTag("es-ES")).apply { strength = Collator.PRIMARY }
    return games.sortedWith(
        compareBy<Game, String>(collator) { metadata[it.file.path]?.title ?: it.title }
            .thenBy { it.file.path }
    )
}
