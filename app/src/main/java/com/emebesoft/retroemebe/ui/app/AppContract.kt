package com.emebesoft.retroemebe.ui.app

/** The screen on display. There is always exactly one. */
internal enum class Destination { Systems, Games, Editor, Scrape, RootFolder, PcCopy, Controllers }

internal data class AppState(
    val destination: Destination = Destination.Systems,
    /** Stack trace of the last crash, shown once when the app opens again. */
    val lastCrash: String? = null,
)

internal sealed interface AppIntent {
    data class Navigate(val destination: Destination) : AppIntent
    data object DismissCrash : AppIntent
}
