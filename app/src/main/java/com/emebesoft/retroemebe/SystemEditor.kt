@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.data.storageRoots
import com.emebesoft.retroemebe.ui.components.TvButton
import com.emebesoft.retroemebe.ui.components.TvPage
import com.emebesoft.retroemebe.ui.components.panelShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class SystemField(val title: String) {
    NAME("Nombre"),
    CORE("Núcleo"),
    EXTENSIONS("Extensiones"),
    FOLDER("Ruta de las ROMs"),
}

@Composable
internal fun SystemEditor(
    existing: GameSystem?,
    canBrowse: Boolean,
    canRequestStorage: Boolean,
    onRequestStorage: () -> Unit,
    onCancel: () -> Unit,
    onSave: (GameSystem) -> Boolean,
    onDelete: () -> Boolean,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val initialFocus = remember { FocusRequester() }
    val fields = rememberLazyListState()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var folder by rememberSaveable { mutableStateOf(existing?.folder.orEmpty()) }
    var core by rememberSaveable { mutableStateOf(existing?.core.orEmpty()) }
    var extensions by rememberSaveable { mutableStateOf(existing?.extensions?.joinToString(", ").orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var field by remember { mutableStateOf<SystemField?>(null) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (browsing) {
        BackHandler { browsing = false }
        FolderPicker(folder, { browsing = false }) {
            folder = it
            error = null
            browsing = false
        }
        return
    }

    fun save() {
        val suffixes = parseExtensions(extensions)
        val coreName = core.trim()
        val directory = folder.trim()
        error = when {
            name.isBlank() -> "Introduce el nombre del sistema."
            !directory.startsWith('/') -> "Elige una carpeta o escribe una ruta que empiece por /."
            coreName.isEmpty() -> "Indica el núcleo instalado en RetroArch."
            !coreName.startsWith('/') && !coreName.matches(Regex("[A-Za-z0-9_.-]+")) ->
                "Introduce el nombre corto del núcleo o la ruta absoluta de su archivo .so."
            suffixes.isEmpty() || suffixes.any { !it.matches(Regex("[a-z0-9]+")) } ->
                "Introduce extensiones válidas separadas por comas."
            else -> null
        }
        if (error != null) return

        val system = GameSystem(
            id = existing?.id ?: newSystemId(),
            name = name.trim(),
            folder = directory,
            extensions = suffixes,
            core = coreName,
        )
        if (!onSave(system)) error = "No se pudo guardar el sistema."
    }

    LaunchedEffect(Unit) {
        if (existing != null) fields.scrollToItem(0)
        initialFocus.requestFocus()
    }

    TvPage {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (existing == null) "Añadir sistema" else "Editar sistema",
                modifier = Modifier.weight(1f),
                color = colors.onBackground,
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
            )
            TvButton("Cancelar", onCancel)
            TvButton("Guardar", { save() }, highlighted = true)
        }

        if (error != null) Text(error.orEmpty(), color = colors.error)
        if (existing == null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    TvButton(
                        label = "Personalizado",
                        onClick = { field = SystemField.NAME },
                        modifier = Modifier.focusRequester(initialFocus),
                    )
                }
                items(presets, key = { it.name }) { preset ->
                    TvButton(
                        label = preset.name,
                        onClick = {
                            name = preset.name
                            core = preset.core
                            extensions = preset.extensions
                            if (folder.isBlank() || presets.any { it.suggestedFolder == folder }) {
                                folder = preset.suggestedFolder
                            }
                            error = null
                        },
                        highlighted = preset.name == name,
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
                    name,
                    { field = SystemField.NAME },
                    if (existing != null) Modifier.focusRequester(initialFocus) else Modifier,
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
                        folder.ifBlank { "Sin seleccionar" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canBrowse) TvButton("Elegir carpeta", { browsing = true })
                        else if (canRequestStorage) TvButton("Permitir acceso", onRequestStorage)
                        TvButton("Escribir ruta", { field = SystemField.FOLDER })
                    }
                }
            }
            item { EditorField(SystemField.CORE, core, { field = SystemField.CORE }) }
            item { EditorField(SystemField.EXTENSIONS, extensions, { field = SystemField.EXTENSIONS }) }
            if (existing != null) {
                item { TvButton("Quitar sistema de la biblioteca", { confirmDelete = true }) }
            }
        }
    }

    field?.let { activeField ->
        val value = when (activeField) {
            SystemField.NAME -> name
            SystemField.CORE -> core
            SystemField.EXTENSIONS -> extensions
            SystemField.FOLDER -> folder
        }
        DisposableEffect(activeField) {
            val input = android.widget.EditText(context).apply {
                setSingleLine()
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                hint = when (activeField) {
                    SystemField.NAME -> "Ej. Super Nintendo"
                    SystemField.CORE -> "Ej. snes9x o ruta del .so"
                    SystemField.EXTENSIONS -> "Ej. sfc, smc, zip"
                    SystemField.FOLDER -> "Ej. /storage/emulated/0/ROMs"
                }
                setText(value)
                setSelection(length())
            }
            val dialog = androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle(activeField.title)
                .setView(input)
                .setNegativeButton("Cancelar") { _, _ -> field = null }
                .setPositiveButton("Aceptar") { _, _ ->
                    val updated = input.text.toString().trim()
                    when (activeField) {
                        SystemField.NAME -> name = updated
                        SystemField.CORE -> core = updated
                        SystemField.EXTENSIONS -> extensions = updated
                        SystemField.FOLDER -> folder = updated
                    }
                    error = null
                    field = null
                }
                .setOnDismissListener { field = null }
                .create()
            dialog.show()
            input.requestFocus()
            dialog.window?.setSoftInputMode(
                android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
            )
            onDispose {
                dialog.setOnDismissListener(null)
                dialog.dismiss()
            }
        }
    }

    if (confirmDelete) {
        DisposableEffect(Unit) {
            val dialog = androidx.appcompat.app.AlertDialog.Builder(context)
                .setTitle("Quitar ${existing?.name.orEmpty()}")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Quitar") { _, _ ->
                    if (!onDelete()) error = "No se pudo quitar el sistema."
                }
                .setOnDismissListener { confirmDelete = false }
                .show()
            onDispose {
                dialog.setOnDismissListener(null)
                dialog.dismiss()
            }
        }
    }
}

@Composable
private fun EditorField(
    field: SystemField,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvButton(
        label = "${field.title} · ${value.ifBlank { "Configurar" }}",
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun FolderPicker(initialFolder: String, onClose: () -> Unit, onChoose: (String) -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val startFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var path by rememberSaveable { mutableStateOf(initialFolder.takeIf { it.isNotBlank() }) }
    var folders by remember { mutableStateOf<List<File>>(emptyList()) }
    var status by remember { mutableStateOf<String?>(null) }
    var canChoose by remember { mutableStateOf(false) }
    val current = path?.let(::File)

    LaunchedEffect(path) {
        folders = emptyList()
        canChoose = false
        listState.scrollToItem(0)
        val result = withContext(Dispatchers.IO) {
            runCatching {
                if (current == null) storageRoots(context) else {
                    val entries = checkNotNull(current.listFiles()) { "No se puede abrir esta carpeta." }
                    entries.filter { it.isDirectory && !it.isHidden }
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                }
            }
        }
        status = result.exceptionOrNull()?.localizedMessage
        folders = result.getOrDefault(emptyList())
        canChoose = current != null && result.isSuccess
        startFocus.requestFocus()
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
                { if (current == null) onClose() else path = null },
                Modifier.focusRequester(startFocus),
            )
            if (canChoose && current != null) {
                TvButton("Usar esta carpeta", { onChoose(current.absolutePath) }, highlighted = true)
            }
        }

        Text(
            current?.absolutePath ?: "Almacenamiento del dispositivo",
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (status != null) Text(status.orEmpty(), color = colors.error)
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val parent = current?.parentFile
            if (parent != null) {
                item { TvButton("Subir un nivel", { path = parent.path }, Modifier.fillMaxWidth()) }
            }
            items(folders, key = { it.path }) { folder ->
                val title = when {
                    current != null -> folder.name
                    folder == Environment.getExternalStorageDirectory() -> "Memoria interna"
                    else -> folder.path
                }
                TvButton("▸  $title", { path = folder.path }, Modifier.fillMaxWidth())
            }
        }
    }
}
