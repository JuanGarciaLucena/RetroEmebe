@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.folders

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import java.io.File

@Composable
internal fun FolderPickerScreen(state: FolderPickerState, onIntent: (FolderPickerIntent) -> Unit) {
    BackHandler { onIntent(FolderPickerIntent.Back) }
    val colors = MaterialTheme.colorScheme
    val startFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val current = state.path?.let(::File)

    LaunchedEffect(state.path) { listState.scrollToItem(0) }
    LaunchedEffect(state.path, state.loading) {
        if (!state.loading) startFocus.requestFocus()
    }

    TvPage {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Carpeta de ROMs",
                modifier = Modifier.weight(1f),
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
            )
            TvButton(
                if (current == null) "Volver" else "Ubicaciones",
                { onIntent(if (current == null) FolderPickerIntent.Back else FolderPickerIntent.BrowseTo(null)) },
                Modifier.focusRequester(startFocus),
            )
            if (state.canChoose && current != null) {
                TvButton(
                    "Usar esta carpeta",
                    { onIntent(FolderPickerIntent.Choose(current.absolutePath)) },
                    highlighted = true,
                )
            }
        }

        Text(
            "Elige la carpeta que contiene una subcarpeta por sistema (megadrive, snes, gba…).",
            color = colors.onSurfaceVariant,
        )
        Text(
            current?.absolutePath ?: "Almacenamiento del dispositivo",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        state.error?.let { Text(it, color = colors.error) }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val parent = current?.parentFile
            if (parent != null) {
                item {
                    TvButton(
                        "Subir un nivel",
                        { onIntent(FolderPickerIntent.BrowseTo(parent.path)) },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            items(state.folders, key = { it.path }) { folder ->
                val title = when {
                    current != null -> folder.name
                    folder == Environment.getExternalStorageDirectory() -> "Memoria interna"
                    else -> folder.path
                }
                TvButton("▸  $title", { onIntent(FolderPickerIntent.BrowseTo(folder.path)) }, Modifier.fillMaxWidth())
            }
        }
    }
}
