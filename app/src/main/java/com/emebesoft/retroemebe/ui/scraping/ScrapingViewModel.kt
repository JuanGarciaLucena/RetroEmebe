package com.emebesoft.retroemebe.ui.scraping

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emebesoft.retroemebe.data.ScreenScraperSettings
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.data.scraper.LibretroScraper
import com.emebesoft.retroemebe.data.scraper.ScrapeManager
import com.emebesoft.retroemebe.data.scraper.ScrapeStatus
import com.emebesoft.retroemebe.data.scraper.ScraperException
import com.emebesoft.retroemebe.data.scraper.ScraperPlatform
import com.emebesoft.retroemebe.data.scraper.ScraperStore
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

@HiltViewModel
internal class ScrapingViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val systems: SystemRepository,
    private val store: ScraperStore,
    private val manager: ScrapeManager,
    private val screenScraper: ScreenScraperSettings,
) : ViewModel() {
    private val _state = MutableStateFlow(ScrapingState(task = manager.task.value))
    val state: StateFlow<ScrapingState> = _state.asStateFlow()

    private val _effects = Channel<ScrapingEffect>(Channel.BUFFERED)
    val effects: Flow<ScrapingEffect> = _effects.receiveAsFlow()

    private var platformsJob: Job? = null

    init {
        savedState.get<String>(KEY_SYSTEM)?.let(::open)
        viewModelScope.launch {
            manager.task.collect { task -> _state.update { it.copy(task = task) } }
        }
    }

    fun onIntent(intent: ScrapingIntent) {
        when (intent) {
            is ScrapingIntent.Open -> open(intent.systemId)
            ScrapingIntent.ChoosePlatform -> choosePlatform()
            is ScrapingIntent.SelectPlatform -> selectPlatform(intent.platform)
            is ScrapingIntent.Start -> start(intent.retryMissing)
            ScrapingIntent.Stop -> manager.stop()
            ScrapingIntent.Back -> {
                if (_state.value.choosingPlatform) _state.update { it.copy(choosingPlatform = false) } else close()
            }
            ScrapingIntent.Close -> close()
            ScrapingIntent.DismissError -> dismissError()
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
            ScrapingState(
                system = system,
                platform = store.platform(system),
                platforms = it.platforms,
                task = manager.task.value,
            )
        }
        viewModelScope.launch {
            val usesScreenScraper = screenScraper.credentials() != null
            _state.update { if (it.system?.id == systemId) it.copy(usesScreenScraper = usesScreenScraper) else it }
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
                if (platforms.isEmpty()) throw ScraperException(UiText.res(R.string.scraper_error_no_platforms))
                _state.update { it.copy(platforms = platforms) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                _state.update { it.copy(error = problem.stackTraceToString(), errorText = problem.toUiText(R.string.scraping_error_unknown)) }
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
                _state.update { it.copy(errorText = UiText.res(R.string.scraping_error_save_platform)) }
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
        _state.update { it.copy(error = null, errorText = null) }
        close()
    }

    private fun close() {
        savedState.remove<String>(KEY_SYSTEM)
        _state.update { it.copy(choosingPlatform = false) }
        _effects.trySend(ScrapingEffect.Closed)
    }

    companion object {
        private const val KEY_SYSTEM = "scrape.system"
    }
}
