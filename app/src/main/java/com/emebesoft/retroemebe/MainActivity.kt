package com.emebesoft.retroemebe

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.emebesoft.retroemebe.scraper.ScrapeErrorDialog
import com.emebesoft.retroemebe.scraper.ScrapeScreen
import com.emebesoft.retroemebe.ui.editor.EditorEffect
import com.emebesoft.retroemebe.ui.editor.EditorIntent
import com.emebesoft.retroemebe.ui.editor.EditorViewModel
import com.emebesoft.retroemebe.ui.editor.SystemEditorScreen
import com.emebesoft.retroemebe.ui.library.LibraryEffect
import com.emebesoft.retroemebe.ui.library.LibraryIntent
import com.emebesoft.retroemebe.ui.library.LibraryScreen
import com.emebesoft.retroemebe.ui.library.LibraryViewModel
import com.emebesoft.retroemebe.ui.theme.RetroEmebeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RetroEmebeTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot(
    library: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory),
    editor: EditorViewModel = viewModel(factory = EditorViewModel.Factory),
) {
    val context = LocalContext.current
    val container = remember(context) { context.appContainer }
    val state by library.state.collectAsStateWithLifecycle()
    val editorState by editor.state.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var scrapeId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastCrash by remember { mutableStateOf(takeLastCrash(context)) }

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
    LaunchedEffect(editor) {
        editor.effects.collect { effect ->
            when (effect) {
                is EditorEffect.Saved -> library.onIntent(LibraryIntent.SystemSaved(effect.id))
                is EditorEffect.Deleted -> library.onIntent(LibraryIntent.SystemDeleted(effect.id))
                EditorEffect.Closed -> Unit
            }
            editing = false
        }
    }

    fun openEditor(systemId: String?) {
        editor.onIntent(EditorIntent.Open(systemId))
        editing = true
    }

    val scraping = state.systems.firstOrNull { it.id == scrapeId }
    if (scraping != null) {
        ScrapeScreen(
            system = scraping,
            store = container.scraperStore,
            activePlatform = container.scraperStore.platform(scraping),
            onSelectPlatform = { container.scraperStore.setPlatform(scraping, it) },
            onClose = {
                scrapeId = null
                library.onIntent(LibraryIntent.ScrapeFinished)
            },
        )
    } else if (editing) {
        SystemEditorScreen(
            state = editorState,
            canBrowse = state.canRead,
            canRequestStorage = state.storageSupported,
            onRequestStorage = { library.onIntent(LibraryIntent.RequestStorage) },
            onIntent = editor::onIntent,
        )
    } else {
        LibraryScreen(
            state = state,
            onIntent = library::onIntent,
            onAddSystem = { openEditor(null) },
            onEditSystem = { state.active?.id?.let { openEditor(it) } },
            onOpenScraper = { scrapeId = state.active?.id },
        )
    }

    lastCrash?.let { details ->
        ScrapeErrorDialog(details, title = "RetroEmebe se cerró por un error") { lastCrash = null }
    }
}
