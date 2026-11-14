package com.emebesoft.retroemebe.ui.scrape

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.emebesoft.retroemebe.RetroEmebeApp
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.scraper.LibretroScraper
import com.emebesoft.retroemebe.scraper.ScrapeManager
import com.emebesoft.retroemebe.scraper.ScrapeStatus
import com.emebesoft.retroemebe.scraper.ScraperException
import com.emebesoft.retroemebe.scraper.ScraperPlatform
import com.emebesoft.retroemebe.scraper.ScraperStore
import kotlinx.coroutines.CancellationException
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

internal class ScrapeViewModel(
    private val savedState: SavedStateHandle,
    private val systems: SystemRepository,
    private val store: ScraperStore,
    private val manager: ScrapeManager,
) : ViewModel() {
    private val _state = MutableStateFlow(ScrapeState(task = manager.task.value))
    val state: StateFlow<ScrapeState> = _state.asStateFlow()

    private val _effects = Channel<ScrapeEffect>(Channel.BUFFERED)
    val effects: Flow<ScrapeEffect> = _effects.receiveAsFlow()

    private var platformsJob: Job? = null

    init {
        savedState.get<String>(KEY_SYSTEM)?.let(::open)
        viewModelScope.launch {
            manager.task.collect { task -> _state.update { it.copy(task = task) } }
        }
    }

    fun onIntent(intent: ScrapeIntent) {
        when (intent) {
            is ScrapeIntent.Open -> open(intent.systemId)
            ScrapeIntent.ChoosePlatform -> choosePlatform()
            is ScrapeIntent.SelectPlatform -> selectPlatform(intent.platform)
            is ScrapeIntent.Start -> start(intent.retryMissing)
            ScrapeIntent.Stop -> manager.stop()
            ScrapeIntent.Back -> {
                if (_state.value.choosingPlatform) _state.update { it.copy(choosingPlatform = false) } else close()
            }
            ScrapeIntent.Close -> close()
            ScrapeIntent.DismissError -> dismissError()
        }
    }

    private fun open(systemId: String) {
        val system = systems.systems.value.firstOrNull { it.id == systemId }
        if (system == null) {
            close()
            return
        }
        savedState[KEY_SYSTEM] = systemId
        // The platform list does not depend on the system, so it is kept between visits.
        _state.update {
            ScrapeState(
                system = system,
                platform = store.platform(system),
                platforms = it.platforms,
                task = manager.task.value,
            )
        }
    }

    private fun choosePlatform() {
        _state.update { it.copy(choosingPlatform = true) }
        val current = _state.value
        if (current.platforms.isNotEmpty() || current.loadingPlatforms) return
        _state.update { it.copy(loadingPlatforms = true) }
        platformsJob = viewModelScope.launch {
            try {
                val platforms = withContext(Dispatchers.IO) { LibretroScraper().platforms() }
                if (platforms.isEmpty()) throw ScraperException("Libretro no devolvió plataformas.")
                _state.update { it.copy(platforms = platforms) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                _state.update { it.copy(error = problem.stackTraceToString()) }
            } finally {
                _state.update { it.copy(loadingPlatforms = false) }
            }
        }
    }

    private fun selectPlatform(platform: ScraperPlatform) {
        val current = _state.value
        val system = current.system ?: return
        if (platform != current.platform) {
            if (!store.setPlatform(system, platform)) {
                _state.update { it.copy(error = "No se pudo guardar la plataforma.") }
                return
            }
            // Results of the previous platform no longer describe this one.
            manager.clear(system.id)
            _state.update { it.copy(platform = platform) }
        }
        _state.update { it.copy(choosingPlatform = false) }
    }

    private fun start(retryMissing: Boolean) {
        val current = _state.value
        val system = current.system ?: return
        val platform = current.platform ?: return
        if (current.dialogError != null) return
        manager.start(system, platform, retryMissing)
    }

    private fun dismissError() {
        val current = _state.value
        val system = current.system
        if (system != null && current.ownTask?.status == ScrapeStatus.Failed) manager.clear(system.id)
        _state.update { it.copy(error = null) }
        close()
    }

    private fun close() {
        savedState.remove<String>(KEY_SYSTEM)
        _state.update { it.copy(choosingPlatform = false) }
        _effects.trySend(ScrapeEffect.Closed)
    }

    companion object {
        private const val KEY_SYSTEM = "scrape.system"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RetroEmebeApp
                ScrapeViewModel(
                    savedState = createSavedStateHandle(),
                    systems = app.container.systems,
                    store = app.container.scraperStore,
                    manager = app.container.scrapeManager,
                )
            }
        }
    }
}
