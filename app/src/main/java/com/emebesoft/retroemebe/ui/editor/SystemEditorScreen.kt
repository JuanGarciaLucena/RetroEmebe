@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.editor

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.emebesoft.retroemebe.presets
import com.emebesoft.retroemebe.ui.components.ConfirmDialog
import com.emebesoft.retroemebe.ui.components.TextInputDialog
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import com.emebesoft.retroemebe.ui.components.panelShape
import java.io.File

/** Storage permission is app-wide, so it comes from the library rather than the editor state. */
@Composable
internal fun SystemEditorScreen(
    state: EditorState,
    canBrowse: Boolean,
    canRequestStorage: Boolean,
    onRequestStorage: () -> Unit,
    onIntent: (EditorIntent) -> Unit,
) {
    BackHandler { onIntent(EditorIntent.Back) }
    val browser = state.browser
    if (browser != null) {
        FolderPicker(browser, onIntent)
        return
    }

    val colors = MaterialTheme.colorScheme
    val initialFocus = remember { FocusRequester() }
    val fields = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (!state.isNew) fields.scrollToItem(0)
        initialFocus.requestFocus()
    }

    TvPage {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (state.isNew) "Añadir sistema" else "Editar sistema",
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            TvButton("Cancelar", { onIntent(EditorIntent.Cancel) })
            TvButton("Guardar", { onIntent(EditorIntent.Save) }, highlighted = true)
        }

        state.error?.let { Text(it, color = colors.error) }
        if (state.isNew) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    TvButton(
                        label = "Personalizado",
                        onClick = { onIntent(EditorIntent.EditField(SystemField.NAME)) },
                        modifier = Modifier.focusRequester(initialFocus),
                    )
                }
                items(presets, key = { it.name }) { preset ->
                    TvButton(
                        label = preset.name,
                        onClick = { onIntent(EditorIntent.ApplyPreset(preset)) },
                        highlighted = preset.name == state.name,
                    )
                }
            }
        }

        LazyColumn(
            state = fields,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                EditorField(
                    SystemField.NAME,
                    state.name,
                    onIntent,
                    if (state.isNew) Modifier else Modifier.focusRequester(initialFocus),
                )
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(colors.surface, panelShape).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Carpeta de ROMs", color = colors.onSurfaceVariant)
                    Text(
                        state.folder.ifBlank { "Sin seleccionar" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canBrowse) TvButton("Elegir carpeta", { onIntent(EditorIntent.OpenBrowser) })
                        else if (canRequestStorage) TvButton("Permitir acceso", onRequestStorage)
                        TvButton("Escribir ruta", { onIntent(EditorIntent.EditField(SystemField.FOLDER)) })
                    }
                }
            }
            item { EditorField(SystemField.CORE, state.core, onIntent) }
            item { EditorField(SystemField.EXTENSIONS, state.extensions, onIntent) }
            if (!state.isNew) {
                item { TvButton("Quitar sistema de la biblioteca", { onIntent(EditorIntent.RequestDelete) }) }
            }
        }
    }

    state.editingField?.let { field ->
        TextInputDialog(
            title = field.title,
            value = state.value(field),
            hint = field.hint,
            onSubmit = { onIntent(EditorIntent.SubmitField(it)) },
            onDismiss = { onIntent(EditorIntent.DismissField) },
        )
    }
    if (state.confirmDelete) {
        ConfirmDialog(
            title = "Quitar ${state.existingName}",
            confirmLabel = "Quitar",
            onConfirm = { onIntent(EditorIntent.ConfirmDelete) },
            onDismiss = { onIntent(EditorIntent.DismissDelete) },
        )
    }
}

@Composable
private fun EditorField(
    field: SystemField,
    value: String,
    onIntent: (EditorIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    TvButton(
        label = "${field.title} · ${value.ifBlank { "Configurar" }}",
        onClick = { onIntent(EditorIntent.EditField(field)) },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun FolderPicker(browser: FolderBrowserState, onIntent: (EditorIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val startFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val current = browser.path?.let(::File)

    LaunchedEffect(browser.path) { listState.scrollToItem(0) }
    LaunchedEffect(browser.path, browser.loading) {
        if (!browser.loading) startFocus.requestFocus()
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
                { onIntent(if (current == null) EditorIntent.Back else EditorIntent.BrowseTo(null)) },
                Modifier.focusRequester(startFocus),
            )
            if (browser.canChoose && current != null) {
                TvButton(
                    "Usar esta carpeta",
                    { onIntent(EditorIntent.ChooseFolder(current.absolutePath)) },
                    highlighted = true,
                )
            }
        }

        Text(
            current?.absolutePath ?: "Almacenamiento del dispositivo",
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        browser.error?.let { Text(it, color = colors.error) }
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
                        { onIntent(EditorIntent.BrowseTo(parent.path)) },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            items(browser.folders, key = { it.path }) { folder ->
                val title = when {
                    current != null -> folder.name
                    folder == Environment.getExternalStorageDirectory() -> "Memoria interna"
                    else -> folder.path
                }
                TvButton("▸  $title", { onIntent(EditorIntent.BrowseTo(folder.path)) }, Modifier.fillMaxWidth())
            }
        }
    }
}
