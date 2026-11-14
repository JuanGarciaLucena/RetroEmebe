package com.emebesoft.retroemebe

import java.io.File
import java.util.Locale
import java.util.UUID

internal data class GameSystem(
    val id: String,
    val name: String,
    val folder: String,
    val extensions: Set<String>,
    val core: String,
)

internal data class SystemPreset(
    val name: String,
    val core: String,
    val extensions: String,
    val suggestedFolder: String = "",
)

internal val presets = listOf(
    SystemPreset(
        "Mega Drive", "genesis_plus_gx", "md, mdx, gen, smd, bin, zip, 7z",
        "/storage/emulated/0/pegasus-frontend/collections/megadrive",
    ),
    SystemPreset("Super Nintendo", "snes9x", "sfc, smc, zip, 7z"),
    SystemPreset("Nintendo NES", "fceumm", "nes, fds, zip, 7z"),
    SystemPreset("Game Boy / Color", "gambatte", "gb, gbc, zip, 7z"),
    SystemPreset("Game Boy Advance", "mgba", "gba, zip, 7z"),
    SystemPreset("Master System", "genesis_plus_gx", "sms, zip, 7z"),
    SystemPreset("Game Gear", "genesis_plus_gx", "gg, zip, 7z"),
    SystemPreset("PC Engine", "mednafen_pce_fast", "pce, cue, chd, zip, 7z"),
    SystemPreset("PlayStation", "pcsx_rearmed", "cue, chd, pbp, m3u"),
    SystemPreset("Nintendo 64", "mupen64plus_next", "n64, v64, z64, zip, 7z"),
    SystemPreset("Arcade (FBNeo)", "fbneo", "zip, 7z"),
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

internal fun newSystemId(): String = UUID.randomUUID().toString()
