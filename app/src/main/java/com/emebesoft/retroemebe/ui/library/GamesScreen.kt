@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.library

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.ui.components.asString
import com.emebesoft.retroemebe.BuildConfig
import coil3.compose.AsyncImage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import java.io.File

/** Games of the active system: alphabetical list on the left, details and cover on the right. */
@Composable
internal fun GamesScreen(
    state: LibraryState,
    onIntent: (LibraryIntent) -> Unit,
    onEditSystem: () -> Unit,
    onOpenScraper: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val active = state.active ?: return
    val games = state.games
    val metadata = state.metadata
    val selectedPath = state.selectedPath
    val loading = state.loading
    val message = state.gamesMessage
    val colors = MaterialTheme.colorScheme
    val primaryFocus = remember { FocusRequester() }
    val gameFocus = remember { FocusRequester() }
    val gamesState = rememberLazyListState()
    val selectedIndex = games.indexOfFirst { it.file.path == selectedPath }
    val currentGame = games.getOrNull(selectedIndex) ?: games.firstOrNull()
    var focusOnGameLoad by remember { mutableStateOf(true) }

    LaunchedEffect(games, loading) {
        if (games.isNotEmpty() && focusOnGameLoad) {
            gamesState.scrollToItem(selectedIndex.coerceAtLeast(0))
            withFrameNanos { }
            gameFocus.requestFocus()
            focusOnGameLoad = false
        } else if (games.isEmpty()) {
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
                active.name,
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 29.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.8).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.canScrape) TvButton(stringResource(R.string.games_scraper), onOpenScraper)
            TvButton(stringResource(R.string.games_reload), {
                focusOnGameLoad = true
                onIntent(LibraryIntent.ReloadGames)
            })
            TvButton(stringResource(R.string.games_edit), onEditSystem, Modifier.focusRequester(primaryFocus))
        }

        state.scrapeNotice?.let { notice ->
            Text(
                notice.asString(),
                color = if (state.scrapeFailed) colors.error else colors.onSurfaceVariant,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (message != null) Text(message.asString(), color = colors.error)
        // Without a scraper, the only source of names, texts and covers is the user's gamelist.xml.
        if (!BuildConfig.SCRAPER && !loading && games.isNotEmpty() && metadata.isEmpty()) {
            Text(
                stringResource(R.string.games_gamelist_hint),
                color = colors.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }

        if (games.isEmpty()) {
            GamePanel(
                modifier = Modifier.weight(1f),
                label = active.name,
                title = when {
                    loading -> stringResource(R.string.games_reading)
                    message != null -> stringResource(R.string.games_unavailable)
                    else -> stringResource(R.string.games_empty)
                },
                detail = active.folder,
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
                        pluralStringResource(R.plurals.games_count, games.size, games.size),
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
                        title = entry?.title ?: currentGame.title,
                        year = entry?.year,
                        // Without scraped data, the file name at least tells which ROM it is.
                        detail = if (entry == null) currentGame.file.name else entry.description,
                        cover = entry?.cover,
                    )
                }
            }
        }
    }
}

@Composable
internal fun GamePanel(
    modifier: Modifier,
    title: String,
    detail: String,
    label: String? = null,
    year: String? = null,
    cover: File? = null,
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
        // With a cover, the texts start at the top, level with it; without one, they stay centred.
        Row(
            modifier = Modifier.fillMaxSize().padding(22.dp),
            verticalAlignment = if (cover != null) Alignment.Top else Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (cover != null) key(cover) {
                CoverImage(cover, Modifier.fillMaxHeight().weight(0.4f), Alignment.TopCenter)
            }
            Column(modifier = Modifier.weight(if (cover == null) 1f else 0.6f)) {
                if (label != null) {
                    Text(
                        label,
                        color = colors.primary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    title,
                    color = colors.onBackground,
                    fontSize = 27.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!year.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        year,
                        color = colors.primary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        detail,
                        color = colors.onSurfaceVariant,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        maxLines = 10,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * A cover from a local file, loaded by Coil off the main thread at the size it is shown and kept
 * in memory, so going back over a game does not decode it again.
 */
@Composable
internal fun CoverImage(file: File, modifier: Modifier, alignment: Alignment = Alignment.Center) {
    AsyncImage(
        model = file,
        contentDescription = stringResource(R.string.games_cover),
        modifier = modifier,
        alignment = alignment,
        contentScale = ContentScale.Fit,
    )
}
