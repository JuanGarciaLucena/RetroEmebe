@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.data.SystemInfo
import com.emebesoft.retroemebe.knownSystem
import com.emebesoft.retroemebe.ui.components.SystemImage
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvIconButton
import com.emebesoft.retroemebe.ui.components.TvPage
import com.emebesoft.retroemebe.ui.components.panelShape
import java.io.File

/** Home screen: one card per system with games. Choosing one opens its game list. */
@Composable
internal fun SystemsScreen(
    state: LibraryState,
    onIntent: (LibraryIntent) -> Unit,
    onOpenSystem: (String) -> Unit,
    onChooseRootFolder: () -> Unit,
    onOpenPcCopy: () -> Unit,
    onOpenControllers: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val systems = state.systems
    val root = state.rootFolder
    val showStorageAction = state.showStorageAction
    val menuOpen = state.settingsOpen
    val primaryFocus = remember { FocusRequester() }
    val cardFocus = remember { FocusRequester() }
    val gearFocus = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    // Coming back from a system puts the focus on its card again.
    val focusIndex = systems.indexOfFirst { it.id == state.active?.id }.coerceAtLeast(0)
    // The card under the focus decides what the panel at the top shows.
    var focusedId by remember { mutableStateOf<String?>(null) }
    val shown = systems.firstOrNull { it.id == focusedId } ?: state.active
    // While the menu is open nothing behind it can take the focus.
    val behindMenu = Modifier.focusProperties { canFocus = !menuOpen }

    BackHandler(enabled = menuOpen) { onIntent(LibraryIntent.CloseSettings) }

    LaunchedEffect(systems.isNotEmpty(), showStorageAction, root == null) {
        if (menuOpen) return@LaunchedEffect
        if (systems.isNotEmpty() && !showStorageAction) {
            gridState.scrollToItem(focusIndex)
            withFrameNanos { }
            cardFocus.requestFocus()
        } else {
            primaryFocus.requestFocus()
        }
    }
    var menuWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(menuOpen) {
        // Closing the menu gives the focus back to the gear.
        if (menuWasOpen && !menuOpen) {
            withFrameNanos { }
            gearFocus.requestFocus()
        }
        menuWasOpen = menuOpen
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                TvIconButton(
                    icon = R.drawable.ic_settings,
                    contentDescription = "Ajustes",
                    onClick = { onIntent(LibraryIntent.OpenSettings) },
                    modifier = behindMenu
                        .focusRequester(gearFocus)
                        .then(
                            if (!showStorageAction && systems.isEmpty() && root != null) {
                                Modifier.focusRequester(primaryFocus)
                            } else Modifier
                        ),
                )
            }

            state.scrapeNotice?.let { notice ->
                Text(
                    notice,
                    color = if (state.scrapeFailed) colors.error else colors.onSurfaceVariant,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            state.systemsMessage?.let { message ->
                Text(message, color = if (showStorageAction) colors.onSurfaceVariant else colors.error)
            }
            if (showStorageAction) {
                TvButton(
                    "Permitir acceso a las ROMs",
                    { onIntent(LibraryIntent.RequestStorage) },
                    behindMenu.focusRequester(primaryFocus),
                )
            }
            if (state.analyzing && systems.isNotEmpty()) {
                Text("Analizando la carpeta de ROMs…", color = colors.onSurfaceVariant)
            }

            if (systems.isEmpty()) {
                if (root == null && !showStorageAction) {
                    TvButton(
                        "Elegir carpeta de ROMs",
                        onChooseRootFolder,
                        behindMenu.focusRequester(primaryFocus),
                        highlighted = true,
                    )
                }
                GamePanel(
                    modifier = Modifier.weight(1f),
                    label = "Tu biblioteca",
                    title = when {
                        root == null -> "Elige tu carpeta de ROMs"
                        state.analyzing -> "Analizando la carpeta…"
                        else -> "No hay sistemas con juegos"
                    },
                    detail = when {
                        root == null ->
                            "Selecciona la carpeta que tiene una subcarpeta por sistema: megadrive, snes, gba, psx…"
                        state.analyzing -> root.orEmpty()
                        else -> "Revisa que $root tenga subcarpetas con nombres como megadrive, snes o gba " +
                            "y pulsa Recargar en el menú de ajustes."
                    },
                )
            } else {
                if (shown != null) SystemHero(shown, state.systemInfo[shown.id])
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 230.dp),
                    state = gridState,
                    modifier = Modifier.weight(1f),
                    // Room for the focused card to grow without being clipped.
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(systems, key = { _, system -> system.id }) { index, system ->
                        SystemCard(
                            system = system,
                            onClick = { onOpenSystem(system.id) },
                            onFocused = { focusedId = system.id },
                            modifier = behindMenu.then(
                                if (index == focusIndex) Modifier.focusRequester(cardFocus) else Modifier
                            ),
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = menuOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xB305080F)))
        }
        AnimatedVisibility(
            visible = menuOpen,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
        ) {
            SettingsMenu(state, onIntent, onChooseRootFolder, onOpenPcCopy, onOpenControllers)
        }
    }
}

@Composable
private fun SettingsMenu(
    state: LibraryState,
    onIntent: (LibraryIntent) -> Unit,
    onChooseRootFolder: () -> Unit,
    onOpenPcCopy: () -> Unit,
    onOpenControllers: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val firstItem = remember { FocusRequester() }
    val canReload = state.rootFolder != null && !state.showStorageAction
    LaunchedEffect(Unit) {
        withFrameNanos { }
        firstItem.requestFocus()
    }
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(360.dp)
            .background(Color(0xFF141C2B))
            .padding(horizontal = 28.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Ajustes", color = colors.onBackground, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        state.rootFolder?.let { root ->
            Text(
                root,
                color = colors.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (canReload) {
            TvButton(
                "Recargar biblioteca",
                { onIntent(LibraryIntent.Refresh) },
                Modifier.fillMaxWidth().focusRequester(firstItem),
            )
        }
        TvButton(
            "Carpeta de ROMs",
            {
                onIntent(LibraryIntent.CloseSettings)
                onChooseRootFolder()
            },
            Modifier.fillMaxWidth().then(if (canReload) Modifier else Modifier.focusRequester(firstItem)),
        )
        TvButton(
            "Copiar ROMs desde PC",
            {
                onIntent(LibraryIntent.CloseSettings)
                onOpenPcCopy()
            },
            Modifier.fillMaxWidth(),
        )
        TvButton(
            "Mandos",
            {
                onIntent(LibraryIntent.CloseSettings)
                onOpenControllers()
            },
            Modifier.fillMaxWidth(),
        )
        TvButton(
            "Ajustes del dispositivo",
            { onIntent(LibraryIntent.OpenDeviceSettings) },
            Modifier.fillMaxWidth(),
        )
        state.settingsError?.let { Text(it, color = colors.error) }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            "Imágenes de consolas: tema «recalbox Next 2025» de Bounitos y la comunidad de Recalbox " +
                "(Supernature2k, Paradadf, Raspac), licencia CC BY-NC-ND 4.0. Los logotipos y marcas " +
                "pertenecen a sus propietarios. Textos de sistemas: Wikipedia (CC BY-SA).",
            color = colors.onSurfaceVariant.copy(alpha = 0.7f),
            fontSize = 11.sp,
            lineHeight = 14.sp,
        )
    }
}

@Composable
private fun SystemCard(
    system: GameSystem,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    var focused by remember { mutableStateOf(false) }
    val scale = if (focused) 1.05f else 1f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clip(shape)
            .background(if (focused) colors.primary else Color(0xFF1B2538))
            .then(if (focused) Modifier else Modifier.border(1.dp, Color(0xFF34445F), shape))
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        SystemImage(
            system.id,
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.45f),
        )
        Text(
            system.id.uppercase(),
            modifier = Modifier.align(Alignment.TopStart),
            color = if (focused) colors.onPrimary else colors.primary,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
        )
        Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth(0.55f)) {
            Text(
                system.name,
                color = if (focused) colors.onPrimary else colors.onBackground,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                makerAndYear(system) ?: File(system.folder).name,
                color = if (focused) colors.onPrimary.copy(alpha = 0.7f) else colors.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Sega · 1988", or null for systems outside the table. */
private fun makerAndYear(system: GameSystem): String? =
    knownSystem(system.id)?.let { listOfNotNull(it.manufacturer, it.year?.toString()).joinToString(" · ") }

/** Photo and Wikipedia summary of the focused system; basic data until the summary arrives. */
@Composable
private fun SystemHero(system: GameSystem, info: SystemInfo?) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(panelShape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF152236), Color(0xFF202B44))))
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The local console picture; Wikipedia's photo only for systems without one.
        val photo = info?.image
        if (hasSystemPicture(system.id)) {
            SystemImage(system.id, Modifier.fillMaxHeight().width(250.dp))
        } else if (photo != null) key(photo) {
            CoverImage(photo, Modifier.fillMaxHeight().width(250.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            makerAndYear(system)?.let {
                Text(
                    it.uppercase(),
                    color = colors.primary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                system.name,
                color = colors.onBackground,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                info?.extract ?: "Carpeta: ${File(system.folder).name}",
                color = colors.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (info != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Texto: Wikipedia (CC BY-SA)",
                    color = colors.onSurfaceVariant.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                )
            }
        }
    }
}

/** Systems with a console picture in assets/systems. */
private val systemPictures = setOf(
    "megadrive", "mastersystem", "gamegear", "segacd", "sega32x", "saturn", "dreamcast",
    "nes", "fds", "snes", "gb", "gbc", "gba", "n64", "nds", "pcengine", "pcenginecd",
    "psx", "psp", "fbneo", "mame", "neogeo", "ngp", "ngpc", "atari2600", "atari7800",
    "lynx", "wonderswan", "wonderswancolor", "msx",
)

private fun hasSystemPicture(systemId: String): Boolean = systemId in systemPictures
