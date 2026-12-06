package com.emebesoft.retroemebe.ui.romfolder

import com.emebesoft.retroemebe.model.UiText
import java.io.File

/** [path] null means the list of storage locations. */
internal data class RomFolderPickerState(
    val path: String? = null,
    val folders: List<File> = emptyList(),
    val loading: Boolean = true,
    val error: UiText? = null,
    val canChoose: Boolean = false,
)

internal sealed interface RomFolderPickerIntent {
    data class Open(val initialPath: String?) : RomFolderPickerIntent
    data class BrowseTo(val path: String?) : RomFolderPickerIntent
    data class Choose(val path: String) : RomFolderPickerIntent
    data object Back : RomFolderPickerIntent
}

/** The picker closes after every effect. */
internal sealed interface RomFolderPickerEffect {
    data class Chosen(val path: String) : RomFolderPickerEffect
    data object Closed : RomFolderPickerEffect
}
