package com.emebesoft.retroemebe.model

import java.io.File
import java.util.Locale

/** A system with games, detected in a subfolder of the ROM folder. [id] is its [KnownSystem.key]. */
internal data class GameSystem(
    val id: String,
    val name: String,
    val folder: String,
    val extensions: Set<String>,
    val core: String,
)

internal data class Game(val file: File) {
    val title = file.nameWithoutExtension
        .replace('_', ' ')
        .replace(Regex("""\s+(\([^()]+\)|\[[^\[\]]+\])(?=\s|$)"""), "")
        .trim()
        .ifEmpty { file.nameWithoutExtension }
}

internal fun parseExtensions(value: String): Set<String> = value
    .split(Regex("[,;\\s]+"))
    .map { it.trimStart('.').lowercase(Locale.ROOT) }
    .filter { it.isNotEmpty() }
    .toSet()
