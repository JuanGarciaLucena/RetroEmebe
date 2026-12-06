package com.emebesoft.retroemebe.ui.navigation

import androidx.lifecycle.SavedStateHandle
import com.emebesoft.retroemebe.LastCrash
import com.emebesoft.retroemebe.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class NavigationViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private fun app(savedState: SavedStateHandle = SavedStateHandle(), crash: String? = null) =
        NavigationViewModel(savedState, LastCrash { crash })

    private fun NavigationViewModel.stack() = state.value.backStack

    @Test
    fun `the app starts on the systems screen`() {
        assertEquals(listOf(Route.Systems), app().stack())
    }

    @Test
    fun `opening screens stacks them and Back closes them one by one`() {
        val app = app()
        app.onIntent(NavigationIntent.Open(Route.Games("snes")))
        app.onIntent(NavigationIntent.Open(Route.SystemEditor("snes")))
        assertEquals(Route.SystemEditor("snes"), app.state.value.current)

        app.onIntent(NavigationIntent.Back)
        assertEquals(listOf(Route.Systems, Route.Games("snes")), app.stack())

        app.onIntent(NavigationIntent.Back)
        app.onIntent(NavigationIntent.Back)
        assertEquals("the systems screen is never closed", listOf(Route.Systems), app.stack())
    }

    @Test
    fun `opening a screen that is already open goes back to it`() {
        val app = app()
        app.onIntent(NavigationIntent.Open(Route.Games("snes")))
        app.onIntent(NavigationIntent.Open(Route.Scraping("snes")))

        app.onIntent(NavigationIntent.Open(Route.Games("snes")))

        assertEquals(listOf(Route.Systems, Route.Games("snes")), app.stack())
    }

    @Test
    fun `the Home button and opening the systems screen close everything else`() {
        val app = app()
        app.onIntent(NavigationIntent.Open(Route.Games("snes")))
        app.onIntent(NavigationIntent.Open(Route.SystemEditor("snes")))

        app.onIntent(NavigationIntent.BackToSystems)
        assertEquals(listOf(Route.Systems), app.stack())

        app.onIntent(NavigationIntent.Open(Route.Credits))
        app.onIntent(NavigationIntent.Open(Route.Systems))
        assertEquals(listOf(Route.Systems), app.stack())
    }

    @Test
    fun `the back stack survives the app being closed by the system`() {
        val savedState = SavedStateHandle()
        app(savedState).apply {
            onIntent(NavigationIntent.Open(Route.Games("megadrive")))
            onIntent(NavigationIntent.Open(Route.Scraping("megadrive")))
        }

        assertEquals(
            listOf(Route.Systems, Route.Games("megadrive"), Route.Scraping("megadrive")),
            app(savedState).stack(),
        )
    }

    @Test
    fun `unknown saved screens are dropped and the systems screen is always first`() {
        val savedState = SavedStateHandle(mapOf("app.backStack" to arrayListOf("removed", "games/", "credits")))
        assertEquals(listOf(Route.Systems, Route.Credits), app(savedState).stack())
    }

    @Test
    fun `every route is kept and read back unchanged`() {
        val routes = listOf(
            Route.Systems, Route.Games("snes"), Route.SystemEditor("psx"), Route.Scraping("n64"), Route.RomFolder,
            Route.PcCopy, Route.Controllers, Route.InstalledApps, Route.ScreenScraperAccount, Route.Credits, Route.Tutorial,
        )
        for (route in routes) assertEquals(route, decodeRoute(route.encode()))
    }

    @Test
    fun `the last crash is shown once and can be dismissed`() {
        val app = app(crash = "java.lang.IllegalStateException: boom")
        assertEquals("java.lang.IllegalStateException: boom", app.state.value.lastCrash)

        app.onIntent(NavigationIntent.DismissCrash)

        assertNull(app.state.value.lastCrash)
    }
}
