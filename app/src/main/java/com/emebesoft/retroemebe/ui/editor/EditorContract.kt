package com.emebesoft.retroemebe.ui.editor

internal enum class SystemField(val title: String, val hint: String) {
    NAME("Nombre", "Ej. Super Nintendo"),
    CORE("Núcleo", "Ej. snes9x o ruta del .so"),
    EXTENSIONS("Extensiones", "Ej. sfc, smc, zip"),
}

/** Adjustments for a detected system. Its folder comes from the analysis and cannot be changed here. */
internal data class EditorState(
    val systemId: String? = null,
    val folder: String = "",
    val name: String = "",
    val core: String = "",
    val extensions: String = "",
    val error: String? = null,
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

internal sealed interface EditorIntent {
    data class Open(val systemId: String) : EditorIntent
    data class EditField(val field: SystemField) : EditorIntent
    data class SubmitField(val value: String) : EditorIntent
    data object DismissField : EditorIntent
    data object Save : EditorIntent
    data object ResetDefaults : EditorIntent
    data object Close : EditorIntent
}

/** The editor closes after every effect. */
internal sealed interface EditorEffect {
    data class Saved(val id: String) : EditorEffect
    data object Closed : EditorEffect
}
