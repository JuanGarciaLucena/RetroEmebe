package com.emebesoft.retroemebe.ui.systemeditor

import androidx.annotation.StringRes
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText

internal enum class SystemField(@StringRes val title: Int, @StringRes val hint: Int) {
    NAME(R.string.system_editor_field_name, R.string.system_editor_field_name_hint),
    CORE(R.string.system_editor_field_core, R.string.system_editor_field_core_hint),
    EXTENSIONS(R.string.system_editor_field_extensions, R.string.system_editor_field_extensions_hint),
}

/** Adjustments for a detected system. Its folder comes from the analysis and cannot be changed here. */
internal data class SystemEditorState(
    val systemId: String? = null,
    val folder: String = "",
    val name: String = "",
    val core: String = "",
    val extensions: String = "",
    val error: UiText? = null,
    val editingField: SystemField? = null,
    /** True when the system has adjustments, so it can go back to the defaults. */
    val customized: Boolean = false,
    /** Core RetroArch used for this system's games, from its history; null if never played there. */
    val detectedCore: String? = null,
    /** The user typed a core, so the detected one is not used. */
    val coreTyped: Boolean = false,
) {
    fun value(field: SystemField): String = when (field) {
        SystemField.NAME -> name
        SystemField.CORE -> core
        SystemField.EXTENSIONS -> extensions
    }
}

internal sealed interface SystemEditorIntent {
    data class Open(val systemId: String) : SystemEditorIntent
    data class EditField(val field: SystemField) : SystemEditorIntent
    data class SubmitField(val value: String) : SystemEditorIntent
    data object DismissField : SystemEditorIntent
    data object Save : SystemEditorIntent
    data object ResetDefaults : SystemEditorIntent
    data object Close : SystemEditorIntent
}

/** The editor closes after every effect. */
internal sealed interface SystemEditorEffect {
    data class Saved(val id: String) : SystemEditorEffect
    data object Closed : SystemEditorEffect
}
