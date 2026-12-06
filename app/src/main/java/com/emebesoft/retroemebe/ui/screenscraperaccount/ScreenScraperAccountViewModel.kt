package com.emebesoft.retroemebe.ui.screenscraperaccount

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.toUiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emebesoft.retroemebe.data.ScreenScraperSettings
import com.emebesoft.retroemebe.di.ScreenScraperCache
import com.emebesoft.retroemebe.data.scraper.ScreenScraperClient
import kotlinx.coroutines.CancellationException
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
import java.io.File

@HiltViewModel
internal class ScreenScraperAccountViewModel @Inject constructor(
    private val settings: ScreenScraperSettings,
    @ScreenScraperCache private val cacheDirectory: File,
) : ViewModel() {
    private val _state = MutableStateFlow(ScreenScraperAccountState())
    val state: StateFlow<ScreenScraperAccountState> = _state.asStateFlow()

    private val _effects = Channel<ScreenScraperAccountEffect>(Channel.BUFFERED)
    val effects: Flow<ScreenScraperAccountEffect> = _effects.receiveAsFlow()

    /** Until the saved values are read, editing would overwrite them with empty fields. */
    private var loaded = false

    fun onIntent(intent: ScreenScraperAccountIntent) {
        when (intent) {
            ScreenScraperAccountIntent.Open -> {
                loaded = false
                _state.value = ScreenScraperAccountState(developerBuiltIn = settings.developerBuiltIn)
                viewModelScope.launch {
                    val credentials = settings.load()
                    _state.update { it.copy(credentials = credentials) }
                    loaded = true
                }
            }
            ScreenScraperAccountIntent.Clear -> viewModelScope.launch {
                val cleared = settings.clear()
                val credentials = settings.load()
                _state.update {
                    it.copy(
                        credentials = credentials,
                        result = if (cleared) UiText.res(R.string.screenscraper_cleared) else null,
                        error = if (cleared) null else UiText.res(R.string.screenscraper_error_clear),
                    )
                }
            }
            is ScreenScraperAccountIntent.Edit -> if (loaded) _state.update { it.copy(editing = intent.field) }
            is ScreenScraperAccountIntent.Submit -> submit(intent.value)
            ScreenScraperAccountIntent.DismissField -> _state.update { it.copy(editing = null) }
            ScreenScraperAccountIntent.Test -> test()
            ScreenScraperAccountIntent.Back -> _effects.trySend(ScreenScraperAccountEffect.Closed)
        }
    }

    private fun submit(value: String) {
        val state = _state.value
        val field = state.editing ?: return
        val credentials = when (field) {
            ScreenScraperField.USER -> state.credentials.copy(user = value)
            ScreenScraperField.PASSWORD -> state.credentials.copy(password = value)
            ScreenScraperField.DEV_ID -> state.credentials.copy(devId = value)
            ScreenScraperField.DEV_PASSWORD -> state.credentials.copy(devPassword = value)
        }
        _state.update { it.copy(credentials = credentials, editing = null, result = null, error = null) }
        viewModelScope.launch {
            val saved = settings.save(credentials)
            val stored = settings.load()
            _state.update { it.copy(credentials = stored, error = if (saved) null else UiText.res(R.string.screenscraper_error_save)) }
        }
    }

    private fun test() {
        val credentials = _state.value.credentials
        if (!credentials.complete) {
            _state.update { it.copy(error = UiText.res(R.string.screenscraper_error_incomplete), result = null) }
            return
        }
        _state.update { it.copy(testing = true, result = null, error = null) }
        viewModelScope.launch {
            try {
                val user = withContext(Dispatchers.IO) { ScreenScraperClient(credentials, cacheDirectory).user() }
                val name = user.name.ifBlank { credentials.user }
                val result = if (user.maxRequestsPerDay > 0) {
                    UiText.res(R.string.screenscraper_connected_quota, name, user.requestsToday, user.maxRequestsPerDay)
                } else {
                    UiText.res(R.string.screenscraper_connected, name)
                }
                _state.update { it.copy(result = result) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                _state.update { it.copy(error = problem.toUiText(R.string.screenscraper_error_connect)) }
            } finally {
                _state.update { it.copy(testing = false) }
            }
        }
    }
}
