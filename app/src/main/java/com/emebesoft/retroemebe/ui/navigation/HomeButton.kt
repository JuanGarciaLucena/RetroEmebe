package com.emebesoft.retroemebe.ui.navigation

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** The TV's Home button, pressed while RetroEmebe is the home screen and already open. */
internal object HomeButton {
    private val _presses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val presses: SharedFlow<Unit> = _presses.asSharedFlow()

    fun pressed() {
        _presses.tryEmit(Unit)
    }
}
