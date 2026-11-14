@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.scraper

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ScrapeScreen(
    system: GameSystem,
    store: ScraperStore,
    activePlatform: ScraperPlatform?,
    onSelectPlatform: (ScraperPlatform) -> Boolean,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var platform by remember { mutableStateOf(activePlatform) }
    var choosingPlatform by remember { mutableStateOf(false) }
    var availablePlatforms by remember { mutableStateOf<List<ScraperPlatform>>(emptyList()) }
    var loadingPlatforms by remember { mutableStateOf(false) }
    var work by remember { mutableStateOf<Job?>(null) }
    var stopping by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<ScrapeProgress?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var scanError by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(choosingPlatform) {
        if (!choosingPlatform || availablePlatforms.isNotEmpty()) return@LaunchedEffect
        loadingPlatforms = true
        try {
            availablePlatforms = withContext(Dispatchers.IO) { LibretroScraper().platforms() }
            if (availablePlatforms.isEmpty()) throw ScraperException("Libretro no devolvió plataformas.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (problem: Exception) {
            scanError = problem.stackTraceToString()
        } finally {
            loadingPlatforms = false
        }
    }

    fun start(retryMissing: Boolean) {
        val selected = platform ?: return
        if (work != null || scanError != null) return
        status = "Leyendo la carpeta de ROMs…"
        progress = null
        work = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    scrapeConsole(system, selected, store, LibretroScraper(), retryMissing) {
                        progress = it
                    }
                }
                status = if (progress?.total == 0) "La carpeta no tiene ROMs para escanear."
                    else "Escaneo terminado."
            } catch (cancelled: CancellationException) {
                status = "Escaneo pausado. Las fichas guardadas se conservan."
                throw cancelled
            } catch (problem: Throwable) {
                scanError = problem.stackTraceToString()
            } finally {
                progress = progress?.copy(currentGame = null)
                work = null
                stopping = false
            }
        }
    }

    fun stop() {
        stopping = true
        status = "Pausando el escaneo…"
        work?.cancel()
    }

    BackHandler {
        when {
            work != null -> stop()
            choosingPlatform -> choosingPlatform = false
            else -> onClose()
        }
    }

    val running = work != null
    val activity = LocalContext.current as? ComponentActivity
    if (running && activity != null) {
        DisposableEffect(activity) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }
    LaunchedEffect(choosingPlatform, running) { focus.requestFocus() }

    TvPage {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (choosingPlatform) "Plataforma de Libretro" else "Escanear · ${system.name}",
                modifier = Modifier.weight(1f),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            if (running) {
                TvButton(
                    if (stopping) "Pausando…" else "Pausar",
                    { stop() },
                    Modifier.focusRequester(focus),
                )
            } else {
                TvButton(
                    "Volver",
                    { if (choosingPlatform) choosingPlatform = false else onClose() },
                    if (choosingPlatform) Modifier.focusRequester(focus) else Modifier,
                )
            }
        }

        if (choosingPlatform) {
            if (loadingPlatforms) Text("Cargando plataformas…")
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(availablePlatforms, key = { it.name }) { item ->
                    TvButton(
                        item.name,
                        {
                            try {
                                if (item != platform) {
                                    check(onSelectPlatform(item)) { "No se pudo guardar la plataforma." }
                                    progress = null
                                    status = null
                                    platform = item
                                }
                                choosingPlatform = false
                            } catch (problem: Exception) {
                                scanError = problem.stackTraceToString()
                            }
                        },
                        Modifier.fillMaxWidth(),
                        highlighted = item == platform,
                    )
                }
            }
        } else {
            val selected = platform
            Text(selected?.name ?: "Elige la plataforma que corresponde a esta consola.")
            if (!running) {
                val primary = Modifier.focusRequester(focus)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected != null) {
                        TvButton(
                            if (progress?.let { it.processed < it.total } == true) {
                                "Reanudar escaneo"
                            } else "Escanear juegos",
                            { start(false) },
                            primary,
                            highlighted = true,
                        )
                    }
                    TvButton("Elegir plataforma", { choosingPlatform = true }, if (selected == null) primary else Modifier)
                }
                if (selected != null && (progress?.missing ?: 1) > 0) {
                    TvButton("Reintentar juegos sin ficha", { start(true) })
                }
            }
            status?.let { Text(it) }
            progress?.let {
                Text("${it.processed} de ${it.total} juegos")
                Text("${it.found} con ficha · ${it.missing} sin coincidencia")
                it.currentGame?.let { name -> Text(name, maxLines = 1) }
            }
        }
    }
    scanError?.let { details ->
        ScrapeErrorDialog(details) { onClose() }
    }
}
