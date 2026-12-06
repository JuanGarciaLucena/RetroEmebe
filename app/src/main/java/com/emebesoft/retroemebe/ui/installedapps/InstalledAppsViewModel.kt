package com.emebesoft.retroemebe.ui.installedapps

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emebesoft.retroemebe.data.InstalledApps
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

@HiltViewModel
internal class InstalledAppsViewModel @Inject constructor(private val installed: InstalledApps) : ViewModel() {
    private val _state = MutableStateFlow(InstalledAppsState())
    val state: StateFlow<InstalledAppsState> = _state.asStateFlow()

    private val _effects = Channel<InstalledAppsEffect>(Channel.BUFFERED)
    val effects: Flow<InstalledAppsEffect> = _effects.receiveAsFlow()

    fun onIntent(intent: InstalledAppsIntent) {
        when (intent) {
            // Read again every time: apps may have been installed or removed meanwhile.
            InstalledAppsIntent.Open -> {
                _state.update { it.copy(loading = it.apps.isEmpty(), error = null) }
                viewModelScope.launch {
                    val apps = withContext(Dispatchers.IO) { runCatching { installed.list() }.getOrDefault(emptyList()) }
                    _state.update { it.copy(apps = apps, loading = false) }
                }
            }
            is InstalledAppsIntent.Launch -> _state.update { it.copy(error = installed.launch(intent.app)) }
            InstalledAppsIntent.Back -> _effects.trySend(InstalledAppsEffect.Closed)
        }
    }
}
