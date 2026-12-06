package com.emebesoft.retroemebe.ui.navigation

import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import android.Manifest
import android.content.ActivityNotFoundException
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.emebesoft.retroemebe.di.AppEntryPoint
import dagger.hilt.android.EntryPointAccessors
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.emebesoft.retroemebe.data.StorageAccess
import com.emebesoft.retroemebe.ui.credits.CreditsScreen
import com.emebesoft.retroemebe.ui.tutorial.TutorialScreen
import com.emebesoft.retroemebe.ui.screenscraperaccount.ScreenScraperAccountEffect
import com.emebesoft.retroemebe.ui.screenscraperaccount.ScreenScraperAccountIntent
import com.emebesoft.retroemebe.ui.screenscraperaccount.ScreenScraperAccountScreen
import com.emebesoft.retroemebe.ui.screenscraperaccount.ScreenScraperAccountViewModel
import com.emebesoft.retroemebe.ui.installedapps.InstalledAppsEffect
import com.emebesoft.retroemebe.ui.installedapps.InstalledAppsIntent
import com.emebesoft.retroemebe.ui.installedapps.InstalledAppsScreen
import com.emebesoft.retroemebe.ui.installedapps.InstalledAppsViewModel
import com.emebesoft.retroemebe.ui.controllers.ControllersEffect
import com.emebesoft.retroemebe.ui.controllers.ControllersIntent
import com.emebesoft.retroemebe.ui.controllers.ControllersScreen
import com.emebesoft.retroemebe.ui.controllers.ControllersViewModel
import com.emebesoft.retroemebe.ui.components.ErrorDetailsDialog
import com.emebesoft.retroemebe.ui.systemeditor.SystemEditorEffect
import com.emebesoft.retroemebe.ui.systemeditor.SystemEditorIntent
import com.emebesoft.retroemebe.ui.systemeditor.SystemEditorViewModel
import com.emebesoft.retroemebe.ui.systemeditor.SystemEditorScreen
import com.emebesoft.retroemebe.ui.romfolder.RomFolderPickerEffect
import com.emebesoft.retroemebe.ui.romfolder.RomFolderPickerIntent
import com.emebesoft.retroemebe.ui.romfolder.RomFolderPickerScreen
import com.emebesoft.retroemebe.ui.romfolder.RomFolderPickerViewModel
import com.emebesoft.retroemebe.ui.library.GamesScreen
import com.emebesoft.retroemebe.ui.library.LibraryEffect
import com.emebesoft.retroemebe.ui.library.LibraryIntent
import com.emebesoft.retroemebe.ui.library.LibraryViewModel
import com.emebesoft.retroemebe.ui.library.SystemsScreen
import com.emebesoft.retroemebe.ui.pccopy.PcCopyEffect
import com.emebesoft.retroemebe.ui.pccopy.PcCopyIntent
import com.emebesoft.retroemebe.ui.pccopy.PcCopyScreen
import com.emebesoft.retroemebe.ui.pccopy.PcCopyViewModel
import com.emebesoft.retroemebe.ui.pccopy.PcStep
import com.emebesoft.retroemebe.ui.scraping.ScrapingEffect
import com.emebesoft.retroemebe.ui.scraping.ScrapingIntent
import com.emebesoft.retroemebe.ui.scraping.ScrapingScreen
import com.emebesoft.retroemebe.ui.scraping.ScrapingViewModel

/**
 * Shows the current destination and connects the screens. ViewModels never call each other:
 * each effect of one screen is turned here into an intent for another.
 */
@Composable
internal fun RetroEmebeNavHost(
    navigation: NavigationViewModel = hiltViewModel(),
    library: LibraryViewModel = hiltViewModel(),
    editor: SystemEditorViewModel = hiltViewModel(),
    scrape: ScrapingViewModel = hiltViewModel(),
    folders: RomFolderPickerViewModel = hiltViewModel(),
    pc: PcCopyViewModel = hiltViewModel(),
    controllers: ControllersViewModel = hiltViewModel(),
    installedApps: InstalledAppsViewModel = hiltViewModel(),
    screenScraper: ScreenScraperAccountViewModel = hiltViewModel(),
) {
    val navigationState by navigation.state.collectAsStateWithLifecycle()
    val libraryState by library.state.collectAsStateWithLifecycle()
    val editorState by editor.state.collectAsStateWithLifecycle()
    val scrapeState by scrape.state.collectAsStateWithLifecycle()
    val foldersState by folders.state.collectAsStateWithLifecycle()
    val pcState by pc.state.collectAsStateWithLifecycle()
    val controllersState by controllers.state.collectAsStateWithLifecycle()
    val installedAppsState by installedApps.state.collectAsStateWithLifecycle()
    val screenScraperState by screenScraper.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val entryPoint = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, AppEntryPoint::class.java)
    }
    val appIcons = entryPoint.installedApps()

    fun navigateTo(route: Route) = navigation.onIntent(NavigationIntent.Open(route))
    fun back() = navigation.onIntent(NavigationIntent.Back)

    val storage = entryPoint.storage()
    val requestPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        library.onIntent(LibraryIntent.StoragePermissionResult(results[Manifest.permission.READ_EXTERNAL_STORAGE] == true))
    }
    // Android 11+: the user turns on "access to all files" in Settings and comes back.
    val requestAllFiles = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        library.onIntent(LibraryIntent.StoragePermissionResult(storage.canRead()))
    }
    fun requestStorage() {
        if (!storage.needsAllFilesAccess) {
            requestPermissions.launch(StorageAccess.permissions)
            return
        }
        val opened = storage.allFilesAccessIntents().any { intent ->
            try {
                requestAllFiles.launch(intent)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
        if (!opened) library.onIntent(LibraryIntent.StoragePermissionResult(storage.canRead()))
    }
    // Android's own folder picker: the only way to get write access to a USB drive.
    val requestFolderAccess = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        pc.onIntent(PcCopyIntent.FolderAccessResult(uri))
    }

    LaunchedEffect(library) {
        library.effects.collect { effect ->
            when (effect) {
                LibraryEffect.RequestStoragePermission -> requestStorage()
            }
        }
    }
    LaunchedEffect(editor) {
        editor.effects.collect { effect ->
            when (effect) {
                is SystemEditorEffect.Saved -> library.onIntent(LibraryIntent.SystemSaved(effect.id))
                SystemEditorEffect.Closed -> Unit
            }
            back()
        }
    }
    LaunchedEffect(scrape) {
        scrape.effects.collect { effect ->
            when (effect) {
                ScrapingEffect.Closed -> {
                    library.onIntent(LibraryIntent.ScrapeFinished)
                    back()
                }
            }
        }
    }
    LaunchedEffect(folders) {
        folders.effects.collect { effect ->
            when (effect) {
                is RomFolderPickerEffect.Chosen -> library.onIntent(LibraryIntent.SetRootFolder(effect.path))
                RomFolderPickerEffect.Closed -> Unit
            }
            back()
        }
    }
    LaunchedEffect(pc) {
        pc.effects.collect { effect ->
            when (effect) {
                is PcCopyEffect.Closed -> {
                    if (effect.copied) library.onIntent(LibraryIntent.Refresh)
                    back()
                }
                PcCopyEffect.RequestStoragePermission -> requestStorage()
                PcCopyEffect.RequestFolderAccess -> try {
                    requestFolderAccess.launch(null)
                } catch (_: ActivityNotFoundException) {
                    pc.onIntent(PcCopyIntent.FolderAccessResult(uri = null, unavailable = true))
                }
            }
        }
    }

    LaunchedEffect(controllers) {
        controllers.effects.collect { effect ->
            when (effect) {
                ControllersEffect.Closed -> back()
            }
        }
    }

    LaunchedEffect(installedApps) {
        installedApps.effects.collect { effect ->
            when (effect) {
                InstalledAppsEffect.Closed -> back()
            }
        }
    }
    LaunchedEffect(screenScraper) {
        screenScraper.effects.collect { effect ->
            when (effect) {
                ScreenScraperAccountEffect.Closed -> back()
            }
        }
    }
    // As the home screen, the Home button always comes back to the systems, with the menu closed.
    LaunchedEffect(Unit) {
        HomeButton.presses.collect {
            library.onIntent(LibraryIntent.CloseSettings)
            navigation.onIntent(NavigationIntent.BackToSystems)
        }
    }

    // Screens about one system need it; if the last analysis removed it, go back to the systems.
    val systemIds = libraryState.systems.map { it.id }.toSet()
    val missingSystem = navigationState.backStack.any { it is Route.OfSystem && it.systemId !in systemIds }
    LaunchedEffect(missingSystem) {
        if (missingSystem) navigation.onIntent(NavigationIntent.BackToSystems)
    }

    KeepScreenOn(libraryState.scrape?.isActive == true || pcState.step == PcStep.Copying)

    NavDisplay(
        backStack = navigationState.backStack,
        // Each screen handles Back itself first (closing a menu, going up a folder…) and then
        // closes through its effect; this only catches what a screen leaves unhandled.
        onBack = ::back,
        // Instant changes of screen, as before: TV boxes are short of power for animations.
        transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        popTransitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        entryProvider = { route ->
            NavEntry(route) {
                when (route) {
                    Route.Systems -> SystemsScreen(
                        state = libraryState,
                        onIntent = library::onIntent,
                        onOpenSystem = { id ->
                            library.onIntent(LibraryIntent.SelectSystem(id))
                            navigateTo(Route.Games(id))
                        },
                        onChooseRootFolder = {
                            folders.onIntent(RomFolderPickerIntent.Open(libraryState.rootFolder))
                            navigateTo(Route.RomFolder)
                        },
                        onOpenPcCopy = {
                            pc.onIntent(PcCopyIntent.Open)
                            navigateTo(Route.PcCopy)
                        },
                        onOpenControllers = {
                            controllers.onIntent(ControllersIntent.Open)
                            navigateTo(Route.Controllers)
                        },
                        onOpenApps = {
                            installedApps.onIntent(InstalledAppsIntent.Open)
                            navigateTo(Route.InstalledApps)
                        },
                        onOpenScreenScraper = {
                            screenScraper.onIntent(ScreenScraperAccountIntent.Open)
                            navigateTo(Route.ScreenScraperAccount)
                        },
                        onOpenCredits = { navigateTo(Route.Credits) },
                        onOpenTutorial = { navigateTo(Route.Tutorial) },
                    )
                    is Route.Games -> {
                        // The library shows the system of the route, also after Android closed the app.
                        LaunchedEffect(route.systemId) { library.onIntent(LibraryIntent.SelectSystem(route.systemId)) }
                        GamesScreen(
                            state = libraryState,
                            onIntent = library::onIntent,
                            onEditSystem = {
                                editor.onIntent(SystemEditorIntent.Open(route.systemId))
                                navigateTo(Route.SystemEditor(route.systemId))
                            },
                            onOpenScraper = {
                                scrape.onIntent(ScrapingIntent.Open(route.systemId))
                                navigateTo(Route.Scraping(route.systemId))
                            },
                            onBack = ::back,
                        )
                    }
                    is Route.SystemEditor -> SystemEditorScreen(state = editorState, onIntent = editor::onIntent)
                    is Route.Scraping -> ScrapingScreen(state = scrapeState, onIntent = scrape::onIntent)
                    Route.RomFolder -> RomFolderPickerScreen(state = foldersState, onIntent = folders::onIntent)
                    Route.PcCopy -> PcCopyScreen(state = pcState, onIntent = pc::onIntent)
                    Route.Controllers -> ControllersScreen(state = controllersState, onIntent = controllers::onIntent)
                    Route.InstalledApps -> InstalledAppsScreen(state = installedAppsState, onIntent = installedApps::onIntent, loadImage = appIcons::image)
                    Route.ScreenScraperAccount -> ScreenScraperAccountScreen(state = screenScraperState, onIntent = screenScraper::onIntent)
                    Route.Credits -> CreditsScreen(onBack = ::back)
                    Route.Tutorial -> TutorialScreen(onClose = ::back)
                }
            }
        },
    )

    navigationState.lastCrash?.let { details ->
        ErrorDetailsDialog(stringResource(R.string.crash_title), details) {
            navigation.onIntent(NavigationIntent.DismissCrash)
        }
    }
}

/** Keeps the TV awake while [enabled], whatever screen is showing. */
@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val activity = LocalContext.current as? ComponentActivity ?: return
    if (!enabled) return
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
