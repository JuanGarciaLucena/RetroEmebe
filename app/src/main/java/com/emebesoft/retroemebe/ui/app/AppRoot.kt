package com.emebesoft.retroemebe.ui.app

import android.Manifest
import android.content.ActivityNotFoundException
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
import com.emebesoft.retroemebe.data.StorageAccess
import com.emebesoft.retroemebe.ui.controllers.ControllersEffect
import com.emebesoft.retroemebe.ui.controllers.ControllersIntent
import com.emebesoft.retroemebe.ui.controllers.ControllersScreen
import com.emebesoft.retroemebe.ui.controllers.ControllersViewModel
import com.emebesoft.retroemebe.ui.components.ErrorDetailsDialog
import com.emebesoft.retroemebe.ui.editor.EditorEffect
import com.emebesoft.retroemebe.ui.editor.EditorIntent
import com.emebesoft.retroemebe.ui.editor.EditorViewModel
import com.emebesoft.retroemebe.ui.editor.SystemEditorScreen
import com.emebesoft.retroemebe.ui.folders.FolderPickerEffect
import com.emebesoft.retroemebe.ui.folders.FolderPickerIntent
import com.emebesoft.retroemebe.ui.folders.FolderPickerScreen
import com.emebesoft.retroemebe.ui.folders.FolderPickerViewModel
import com.emebesoft.retroemebe.ui.library.GamesScreen
import com.emebesoft.retroemebe.ui.library.LibraryEffect
import com.emebesoft.retroemebe.ui.library.LibraryIntent
import com.emebesoft.retroemebe.ui.library.LibraryViewModel
import com.emebesoft.retroemebe.ui.library.SystemsScreen
import com.emebesoft.retroemebe.ui.pc.PcCopyEffect
import com.emebesoft.retroemebe.ui.pc.PcCopyIntent
import com.emebesoft.retroemebe.ui.pc.PcCopyScreen
import com.emebesoft.retroemebe.ui.pc.PcCopyViewModel
import com.emebesoft.retroemebe.ui.pc.PcStep
import com.emebesoft.retroemebe.ui.scrape.ScrapeEffect
import com.emebesoft.retroemebe.ui.scrape.ScrapeIntent
import com.emebesoft.retroemebe.ui.scrape.ScrapeScreen
import com.emebesoft.retroemebe.ui.scrape.ScrapeViewModel

/** Destinations that show one system, and so need one to exist. */
private val systemDestinations = setOf(Destination.Games, Destination.Editor, Destination.Scrape)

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
    pc: PcCopyViewModel = viewModel(factory = PcCopyViewModel.Factory),
    controllers: ControllersViewModel = viewModel(factory = ControllersViewModel.Factory),
) {
    val appState by app.state.collectAsStateWithLifecycle()
    val libraryState by library.state.collectAsStateWithLifecycle()
    val editorState by editor.state.collectAsStateWithLifecycle()
    val scrapeState by scrape.state.collectAsStateWithLifecycle()
    val foldersState by folders.state.collectAsStateWithLifecycle()
    val pcState by pc.state.collectAsStateWithLifecycle()
    val controllersState by controllers.state.collectAsStateWithLifecycle()

    fun navigate(destination: Destination) = app.onIntent(AppIntent.Navigate(destination))

    val requestStorage = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        library.onIntent(LibraryIntent.StoragePermissionResult(results[Manifest.permission.READ_EXTERNAL_STORAGE] == true))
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
                LibraryEffect.RequestStoragePermission -> requestStorage.launch(StorageAccess.permissions)
            }
        }
    }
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
    LaunchedEffect(pc) {
        pc.effects.collect { effect ->
            when (effect) {
                is PcCopyEffect.Closed -> {
                    if (effect.copied) library.onIntent(LibraryIntent.Refresh)
                    navigate(Destination.Systems)
                }
                PcCopyEffect.RequestStoragePermission -> requestStorage.launch(StorageAccess.permissions)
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
                ControllersEffect.Closed -> navigate(Destination.Systems)
            }
        }
    }

    // Screens about one system need one; if the last analysis removed it, go back to the systems.
    val destination = appState.destination
    val noSystem = libraryState.active == null
    LaunchedEffect(destination, noSystem) {
        if (noSystem && destination in systemDestinations) navigate(Destination.Systems)
    }

    KeepScreenOn(libraryState.scrape?.isActive == true || pcState.step == PcStep.Copying)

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
            onOpenPcCopy = {
                pc.onIntent(PcCopyIntent.Open)
                navigate(Destination.PcCopy)
            },
            onOpenControllers = {
                controllers.onIntent(ControllersIntent.Open)
                navigate(Destination.Controllers)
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
        Destination.PcCopy -> PcCopyScreen(state = pcState, onIntent = pc::onIntent)
        Destination.Controllers -> ControllersScreen(state = controllersState, onIntent = controllers::onIntent)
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
