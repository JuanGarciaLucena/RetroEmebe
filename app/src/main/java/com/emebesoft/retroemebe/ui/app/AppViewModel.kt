package com.emebesoft.retroemebe.ui.app

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.emebesoft.retroemebe.RetroEmebeApp
import com.emebesoft.retroemebe.takeLastCrash
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Owns navigation and app-wide notices. */
internal class AppViewModel(
    private val savedState: SavedStateHandle,
    lastCrash: String?,
) : ViewModel() {
    private val _state = MutableStateFlow(AppState(destination = restoreDestination(), lastCrash = lastCrash))
    val state: StateFlow<AppState> = _state.asStateFlow()

    fun onIntent(intent: AppIntent) {
        when (intent) {
            is AppIntent.Navigate -> {
                savedState[KEY_DESTINATION] = intent.destination.name
                _state.update { it.copy(destination = intent.destination) }
            }
            AppIntent.DismissCrash -> _state.update { it.copy(lastCrash = null) }
        }
    }

    private fun restoreDestination(): Destination =
        savedState.get<String>(KEY_DESTINATION)
            ?.let { name -> Destination.entries.firstOrNull { it.name == name } }
            ?: Destination.Systems

    companion object {
        private const val KEY_DESTINATION = "app.destination"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RetroEmebeApp
                AppViewModel(createSavedStateHandle(), takeLastCrash(app))
            }
        }
    }
}
