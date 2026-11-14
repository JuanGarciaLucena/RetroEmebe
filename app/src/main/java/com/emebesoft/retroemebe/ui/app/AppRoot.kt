package com.emebesoft.retroemebe.ui.app

import android.Manifest
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.emebesoft.retroemebe.ui.components.ErrorDetailsDialog
import com.emebesoft.retroemebe.ui.editor.EditorEffect
import com.emebesoft.retroemebe.ui.editor.EditorIntent
import com.emebesoft.retroemebe.ui.editor.EditorViewModel
import com.emebesoft.retroemebe.ui.editor.SystemEditorScreen
import com.emebesoft.retroemebe.ui.folders.FolderPickerEffect
import com.emebesoft.retroemebe.ui.folders.FolderPickerIntent
import com.emebesoft.retroemebe.ui.folders.FolderPickerScreen
import com.emebesoft.retroemebe.ui.folders.FolderPickerViewModel
import com.emebesoft.retroemebe.ui.library.LibraryEffect
import com.emebesoft.retroemebe.ui.library.LibraryIntent
import com.emebesoft.retroemebe.ui.library.GamesScreen
import com.emebesoft.retroemebe.ui.library.LibraryViewModel
import com.emebesoft.retroemebe.ui.library.SystemsScreen
import com.emebesoft.retroemebe.ui.scrape.ScrapeEffect
import com.emebesoft.retroemebe.ui.scrape.ScrapeIntent
import com.emebesoft.retroemebe.ui.scrape.ScrapeScreen
import com.emebesoft.retroemebe.ui.scrape.ScrapeViewModel

/**
 * Shows the current destination and connects the screens. ViewModels never call each other:
 * each effect of one screen is turned here into an intent for another.
 */
@Composable
internal fun AppRoot(
    app: AppViewModel = viewModel(factory = AppViewModel.Factory),
    library: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory),
    editor: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
    scrape: ScrapeViewModel = viewModel(factory = ScrapeViewModel.Factory),
    folders: FolderPickerViewModel = viewModel(factory = FolderPickerViewModel.Factory),
) {
    val appState by app.state.collectAsStateWithLifecycle()
    val libraryState by library.state.collectAsStateWithLifecycle()
    val editorState by editor.state.collectAsStateWithLifecycle()
    val scrapeState by scrape.state.collectAsStateWithLifecycle()
    val foldersState by folders.state.collectAsStateWithLifecycle()

    val requestStorage = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        library.onIntent(LibraryIntent.StoragePermissionResult(granted))
    }

    LaunchedEffect(library) {
        library.effects.collect { effect ->
            when (effect) {
                LibraryEffect.RequestStoragePermission ->
                    requestStorage.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }
    fun navigate(destination: Destination) = app.onIntent(AppIntent.Navigate(destination))

    LaunchedEffect(editor) {
        editor.effects.collect { effect ->
            when (effect) {
                is EditorEffect.Saved -> library.onIntent(LibraryIntent.SystemSaved(effect.id))
                EditorEffect.Closed -> Unit
            }
            navigate(Destination.Games)
        }
    }
    LaunchedEffect(scrape) {
        scrape.effects.collect { effect ->
            when (effect) {
                ScrapeEffect.Closed -> {
                    library.onIntent(LibraryIntent.ScrapeFinished)
                    navigate(Destination.Games)
                }
            }
        }
    }
    LaunchedEffect(folders) {
        folders.effects.collect { effect ->
            when (effect) {
                is FolderPickerEffect.Chosen -> library.onIntent(LibraryIntent.SetRootFolder(effect.path))
                FolderPickerEffect.Closed -> Unit
            }
            navigate(Destination.Systems)
        }
    }

    // Screens about one system need one; if the last analysis removed it, go back to the systems.
    val destination = appState.destination
    val noSystem = libraryState.active == null
    LaunchedEffect(destination, noSystem) {
        if (noSystem && destination != Destination.Systems && destination != Destination.RootFolder) {
            navigate(Destination.Systems)
        }
    }

    KeepScreenOn(libraryState.scrape?.isActive == true)

    when (destination) {
        Destination.Systems -> SystemsScreen(
            state = libraryState,
            onIntent = library::onIntent,
            onOpenSystem = { id ->
                library.onIntent(LibraryIntent.SelectSystem(id))
                navigate(Destination.Games)
            },
            onChooseRootFolder = {
                folders.onIntent(FolderPickerIntent.Open(libraryState.rootFolder))
                navigate(Destination.RootFolder)
            },
        )
        Destination.Games -> GamesScreen(
            state = libraryState,
            onIntent = library::onIntent,
            onEditSystem = {
                libraryState.active?.id?.let { id ->
                    editor.onIntent(EditorIntent.Open(id))
                    navigate(Destination.Editor)
                }
            },
            onOpenScraper = {
                libraryState.active?.id?.let { id ->
                    scrape.onIntent(ScrapeIntent.Open(id))
                    navigate(Destination.Scrape)
                }
            },
            onBack = { navigate(Destination.Systems) },
        )
        Destination.Editor -> SystemEditorScreen(state = editorState, onIntent = editor::onIntent)
        Destination.Scrape -> ScrapeScreen(state = scrapeState, onIntent = scrape::onIntent)
        Destination.RootFolder -> FolderPickerScreen(state = foldersState, onIntent = folders::onIntent)
    }

    appState.lastCrash?.let { details ->
        ErrorDetailsDialog("RetroEmebe se cerró por un error", details) {
            app.onIntent(AppIntent.DismissCrash)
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
