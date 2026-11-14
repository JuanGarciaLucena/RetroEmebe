package com.emebesoft.retroemebe

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
private fun AppRoot(viewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.Factory)) {
    val context = LocalContext.current
    val container = remember(context) { context.appContainer }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var scrapeId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastCrash by remember { mutableStateOf(takeLastCrash(context)) }

    val requestStorage = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onIntent(LibraryIntent.StoragePermissionResult(granted))
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                LibraryEffect.RequestStoragePermission ->
                    requestStorage.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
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
                viewModel.onIntent(LibraryIntent.ScrapeFinished)
            },
        )
    } else if (editorId != null) {
        val existing = state.systems.firstOrNull { it.id == editorId }
        BackHandler { editorId = null }
        SystemEditor(
            existing = existing,
            canBrowse = state.canRead,
            canRequestStorage = state.storageSupported,
            onRequestStorage = { viewModel.onIntent(LibraryIntent.RequestStorage) },
            onCancel = { editorId = null },
            onSave = { system ->
                val saved = container.systems.upsert(system)
                if (saved) {
                    viewModel.onIntent(LibraryIntent.SystemSaved(system.id))
                    editorId = null
                }
                saved
            },
            onDelete = delete@{
                val id = existing?.id ?: return@delete false
                val removed = container.systems.remove(id)
                if (removed) {
                    viewModel.onIntent(LibraryIntent.SystemDeleted(id))
                    editorId = null
                }
                removed
            },
        )
    } else {
        LibraryScreen(
            state = state,
            onIntent = viewModel::onIntent,
            onAddSystem = { editorId = "new" },
            onEditSystem = { editorId = state.active?.id },
            onOpenScraper = { scrapeId = state.active?.id },
        )
    }

    lastCrash?.let { details ->
        ScrapeErrorDialog(details, title = "RetroEmebe se cerró por un error") { lastCrash = null }
    }
}
