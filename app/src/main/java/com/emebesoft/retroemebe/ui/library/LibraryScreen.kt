@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.library

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import com.emebesoft.retroemebe.ui.components.panelShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun LibraryScreen(
    state: LibraryState,
    onIntent: (LibraryIntent) -> Unit,
    onAddSystem: () -> Unit,
    onEditSystem: () -> Unit,
    onOpenScraper: () -> Unit,
) {
    val systems = state.systems
    val active = state.active
    val games = state.games
    val metadata = state.metadata
    val selectedPath = state.selectedPath
    val loading = state.loading
    val message = state.message
    val showStorageAction = state.showStorageAction
    val colors = MaterialTheme.colorScheme
    val primaryFocus = remember { FocusRequester() }
    val gameFocus = remember { FocusRequester() }
    val systemsState = rememberLazyListState()
    val gamesState = rememberLazyListState()
    val selectedIndex = games.indexOfFirst { it.file.path == selectedPath }
    val currentGame = games.getOrNull(selectedIndex) ?: games.firstOrNull()
    val activeIndex = systems.indexOfFirst { it.id == active?.id }
    var focusOnGameLoad by remember { mutableStateOf(true) }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) systemsState.scrollToItem(activeIndex)
    }
    LaunchedEffect(active?.id, showStorageAction) {
        if (showStorageAction || active == null) primaryFocus.requestFocus()
    }
    LaunchedEffect(games, loading) {
        if (games.isNotEmpty() && focusOnGameLoad) {
            gamesState.scrollToItem(selectedIndex.coerceAtLeast(0))
            withFrameNanos { }
            gameFocus.requestFocus()
            focusOnGameLoad = false
        } else if (games.isEmpty() && !loading && active != null && !showStorageAction) {
            primaryFocus.requestFocus()
        }
    }

    TvPage {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "RetroEmebe",
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 29.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.8).sp,
            )
            if (state.canScrape) TvButton("Scraper", onOpenScraper)
            if (active != null && !showStorageAction) {
                TvButton("Recargar", {
                    focusOnGameLoad = true
                    onIntent(LibraryIntent.Refresh)
                })
                TvButton("Editar", onEditSystem, Modifier.focusRequester(primaryFocus))
            }
            TvButton(
                "+ Sistema",
                onAddSystem,
                if (active == null && !showStorageAction) Modifier.focusRequester(primaryFocus)
                else Modifier,
            )
        }

        if (systems.isNotEmpty()) {
            LazyRow(
                state = systemsState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(systems, key = { it.id }) { system ->
                    TvButton(
                        label = system.name,
                        onClick = {
                            if (active?.id != system.id) focusOnGameLoad = true
                            onIntent(LibraryIntent.SelectSystem(system.id))
                        },
                        highlighted = system.id == active?.id,
                    )
                }
            }
        }

        if (message != null) {
            Text(message, color = if (showStorageAction) colors.onSurfaceVariant else colors.error)
        }
        if (showStorageAction) {
            TvButton(
                "Permitir acceso a las ROMs",
                { onIntent(LibraryIntent.RequestStorage) },
                Modifier.focusRequester(primaryFocus),
            )
        }

        if (active == null) {
            GamePanel(
                modifier = Modifier.weight(1f),
                label = "Tu biblioteca",
                title = "Añade tu primera consola",
                detail = "Selecciona su carpeta de ROMs y el núcleo que usas en RetroArch.",
            )
        } else if (games.isEmpty()) {
            GamePanel(
                modifier = Modifier.weight(1f),
                label = active.name,
                title = when {
                    loading -> "Leyendo la carpeta…"
                    message != null -> "Biblioteca no disponible"
                    else -> "No hay juegos en esta carpeta"
                },
                detail = if (showStorageAction) "" else active.folder,
            )
        } else {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(
                    modifier = Modifier.weight(0.47f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        if (games.size == 1) "1 JUEGO" else "${games.size} JUEGOS",
                        color = colors.onSurfaceVariant,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    )
                    LazyColumn(
                        state = gamesState,
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(games, key = { _, game -> game.file.path }) { index, game ->
                            TvButton(
                                label = metadata[game.file.path]?.title ?: game.title,
                                onClick = { onIntent(LibraryIntent.Play(game)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (index == selectedIndex.coerceAtLeast(0)) {
                                            Modifier.focusRequester(gameFocus)
                                        } else Modifier
                                    )
                                    .onFocusChanged {
                                        if (it.isFocused && selectedPath != game.file.path) {
                                            onIntent(LibraryIntent.SelectGame(game.file.path))
                                        }
                                    },
                                highlighted = game == currentGame,
                            )
                        }
                    }
                }
                if (currentGame != null) {
                    val entry = metadata[currentGame.file.path]
                    GamePanel(
                        modifier = Modifier.weight(0.53f).fillMaxHeight(),
                        label = active.name,
                        title = entry?.title ?: currentGame.title,
                        detail = entry?.description?.ifBlank { null } ?: currentGame.file.name,
                        cover = entry?.cover,
                        onPlay = { onIntent(LibraryIntent.Play(currentGame)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GamePanel(
    modifier: Modifier,
    label: String,
    title: String,
    detail: String,
    cover: File? = null,
    onPlay: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(panelShape)
            .border(1.dp, Color(0xFF34445F), panelShape)
            .background(
                Brush.horizontalGradient(listOf(Color(0xFF152236), Color(0xFF202B44))),
                panelShape,
            ),
    ) {
        Canvas(
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.55f)
        ) {
            val center = Offset(size.width * 0.74f, size.height * 0.47f)
            val gap = minOf(size.width, size.height) / 10
            repeat(9) { index ->
                drawCircle(
                    color = Color(0x304B648D),
                    center = center,
                    radius = gap * (index + 1),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (cover != null) key(cover) {
                CoverImage(cover, Modifier.fillMaxHeight(0.86f).weight(0.35f))
            }
            Column(
                modifier = Modifier.weight(if (cover == null) 1f else 0.65f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    label,
                    color = colors.primary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    title,
                    color = colors.onBackground,
                    fontSize = 27.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(detail, color = colors.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (onPlay != null) {
                    Spacer(Modifier.height(12.dp))
                    TvButton("Jugar", onPlay, Modifier.width(114.dp), highlighted = true)
                }
            }
        }
    }
}

@Composable
private fun CoverImage(file: File, modifier: Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                val options = BitmapFactory.Options().apply { inSampleSize = 1 }
                while (maxOf(bounds.outWidth, bounds.outHeight) / options.inSampleSize > 960) {
                    options.inSampleSize *= 2
                }
                BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it, contentDescription = "Carátula", contentScale = ContentScale.Fit) }
    }
}
