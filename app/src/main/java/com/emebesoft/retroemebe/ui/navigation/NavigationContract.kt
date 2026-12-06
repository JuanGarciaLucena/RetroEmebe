package com.emebesoft.retroemebe.ui.navigation

/**
 * The app's screens, typed: the ones about one system carry its id. The back stack is a list of
 * them, kept by [NavigationViewModel]; the last one is on display.
 */
internal sealed interface Route {
    /** Screens about one system; they close if the system disappears from the library. */
    sealed interface OfSystem : Route {
        val systemId: String
    }

    data object Systems : Route
    data class Games(override val systemId: String) : OfSystem
    data class SystemEditor(override val systemId: String) : OfSystem
    data class Scraping(override val systemId: String) : OfSystem
    data object RomFolder : Route
    data object PcCopy : Route
    data object Controllers : Route
    data object InstalledApps : Route
    data object ScreenScraperAccount : Route
    data object Credits : Route
    data object Tutorial : Route
}

/** How a route is kept when Android closes the app in the background: "games/snes", "credits". */
internal fun Route.encode(): String = when (this) {
    Route.Systems -> "systems"
    is Route.Games -> "games/$systemId"
    is Route.SystemEditor -> "systemEditor/$systemId"
    is Route.Scraping -> "scraping/$systemId"
    Route.RomFolder -> "romFolder"
    Route.PcCopy -> "pcCopy"
    Route.Controllers -> "controllers"
    Route.InstalledApps -> "installedApps"
    Route.ScreenScraperAccount -> "screenScraperAccount"
    Route.Credits -> "credits"
    Route.Tutorial -> "tutorial"
}

/** The route kept by [encode]; null for anything else (a screen removed in an update, say). */
internal fun decodeRoute(text: String): Route? {
    val name = text.substringBefore('/')
    val systemId = text.substringAfter('/', "").takeIf { it.isNotEmpty() }
    return when (name) {
        "systems" -> Route.Systems
        "games" -> systemId?.let(Route::Games)
        "systemEditor" -> systemId?.let(Route::SystemEditor)
        "scraping" -> systemId?.let(Route::Scraping)
        "romFolder" -> Route.RomFolder
        "pcCopy" -> Route.PcCopy
        "controllers" -> Route.Controllers
        "installedApps" -> Route.InstalledApps
        "screenScraperAccount" -> Route.ScreenScraperAccount
        "credits" -> Route.Credits
        "tutorial" -> Route.Tutorial
        else -> null
    }
}

internal data class NavigationState(
    /** Always starts with [Route.Systems]; the last route is the screen on display. */
    val backStack: List<Route> = listOf(Route.Systems),
    /** Stack trace of the last crash, shown once when the app opens again. */
    val lastCrash: String? = null,
) {
    val current: Route get() = backStack.last()
}

internal sealed interface NavigationIntent {
    /** Opens [route] on top; if it is already open further down, goes back to it instead. */
    data class Open(val route: Route) : NavigationIntent
    /** Closes the screen on display (never the systems screen). */
    data object Back : NavigationIntent
    /** Closes everything but the systems screen, as the Home button does. */
    data object BackToSystems : NavigationIntent
    data object DismissCrash : NavigationIntent
}
