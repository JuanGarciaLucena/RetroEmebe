package com.emebesoft.retroemebe.ui.folders

import java.io.File

/** [path] null means the list of storage locations. */
internal data class FolderPickerState(
    val path: String? = null,
    val folders: List<File> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val canChoose: Boolean = false,
)

internal sealed interface FolderPickerIntent {
    data class Open(val initialPath: String?) : FolderPickerIntent
    data class BrowseTo(val path: String?) : FolderPickerIntent
    data class Choose(val path: String) : FolderPickerIntent
    data object Back : FolderPickerIntent
}

/** The picker closes after every effect. */
internal sealed interface FolderPickerEffect {
    data class Chosen(val path: String) : FolderPickerEffect
    data object Closed : FolderPickerEffect
}
