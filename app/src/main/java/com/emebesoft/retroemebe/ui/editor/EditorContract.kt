package com.emebesoft.retroemebe.ui.editor

import com.emebesoft.retroemebe.SystemPreset
import java.io.File

internal enum class SystemField(val title: String, val hint: String) {
    NAME("Nombre", "Ej. Super Nintendo"),
    CORE("Núcleo", "Ej. snes9x o ruta del .so"),
    EXTENSIONS("Extensiones", "Ej. sfc, smc, zip"),
    FOLDER("Ruta de las ROMs", "Ej. /storage/emulated/0/ROMs"),
}

/** Everything the system editor shows. [existingId] is null while adding a new system. */
internal data class EditorState(
    val existingId: String? = null,
    val existingName: String = "",
    val name: String = "",
    val folder: String = "",
    val core: String = "",
    val extensions: String = "",
    val error: String? = null,
    val editingField: SystemField? = null,
    val confirmDelete: Boolean = false,
    val browser: FolderBrowserState? = null,
) {
    val isNew: Boolean get() = existingId == null

    fun value(field: SystemField): String = when (field) {
        SystemField.NAME -> name
        SystemField.CORE -> core
        SystemField.EXTENSIONS -> extensions
        SystemField.FOLDER -> folder
    }
}

/** Folder picker; [path] null means the list of storage locations. */
internal data class FolderBrowserState(
    val path: String? = null,
    val folders: List<File> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val canChoose: Boolean = false,
)

internal sealed interface EditorIntent {
    /** Starts editing: null adds a new system. */
    data class Open(val systemId: String?) : EditorIntent
    data class ApplyPreset(val preset: SystemPreset) : EditorIntent
    data class EditField(val field: SystemField) : EditorIntent
    data class SubmitField(val value: String) : EditorIntent
    data object DismissField : EditorIntent
    data object Save : EditorIntent
    data object RequestDelete : EditorIntent
    data object ConfirmDelete : EditorIntent
    data object DismissDelete : EditorIntent
    data object OpenBrowser : EditorIntent
    data class BrowseTo(val path: String?) : EditorIntent
    data class ChooseFolder(val path: String) : EditorIntent
    data object Back : EditorIntent
    data object Cancel : EditorIntent
}

/** The editor closes after every effect. */
internal sealed interface EditorEffect {
    data class Saved(val id: String) : EditorEffect
    data class Deleted(val id: String) : EditorEffect
    data object Closed : EditorEffect
}
