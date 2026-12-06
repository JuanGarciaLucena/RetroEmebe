package com.emebesoft.retroemebe.ui.navigation

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.emebesoft.retroemebe.LastCrash
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Owns navigation (the back stack of typed routes) and app-wide notices. */
@HiltViewModel
internal class NavigationViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    lastCrash: LastCrash,
) : ViewModel() {
    private val _state = MutableStateFlow(NavigationState(backStack = restoreBackStack(), lastCrash = lastCrash.take()))
    val state: StateFlow<NavigationState> = _state.asStateFlow()

    fun onIntent(intent: NavigationIntent) {
        val stack = _state.value.backStack
        when (intent) {
            is NavigationIntent.Open -> setBackStack(
                when (val route = intent.route) {
                    Route.Systems -> listOf(Route.Systems)
                    in stack -> stack.subList(0, stack.indexOf(route) + 1).toList()
                    else -> stack + route
                }
            )
            NavigationIntent.Back -> if (stack.size > 1) setBackStack(stack.dropLast(1))
            NavigationIntent.BackToSystems -> setBackStack(listOf(Route.Systems))
            NavigationIntent.DismissCrash -> _state.update { it.copy(lastCrash = null) }
        }
    }

    /** Single entry point for navigation; also keeps the back stack across process death. */
    private fun setBackStack(stack: List<Route>) {
        savedState[KEY_BACK_STACK] = ArrayList(stack.map { it.encode() })
        _state.update { it.copy(backStack = stack) }
    }

    private fun restoreBackStack(): List<Route> {
        val saved = savedState.get<List<String>>(KEY_BACK_STACK).orEmpty().mapNotNull(::decodeRoute)
        return listOf(Route.Systems) + saved.filter { it != Route.Systems }
    }

    companion object {
        private const val KEY_BACK_STACK = "app.backStack"
    }
}
