package com.emebesoft.retroemebe

import com.emebesoft.retroemebe.scraper.normalizedName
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

/** A system RetroEmebe recognises from the name of its folder, with the defaults to run it. */
internal data class KnownSystem(
    val key: String,
    val name: String,
    val core: String,
    val extensions: Set<String>,
    val folderNames: Set<String>,
)

/** Folder names are compared without case, accents, spaces or symbols: "Mega Drive" == "megadrive". */
internal fun folderKey(name: String): String = normalizedName(name)

private fun known(
    key: String,
    name: String,
    core: String,
    extensions: String,
    vararg folderNames: String,
) = KnownSystem(
    key = key,
    name = name,
    core = core,
    extensions = parseExtensions(extensions),
    folderNames = (folderNames.toList() + key + name).map(::folderKey).toSet(),
)

/** To recognise another folder name, add it to the system's list. */
internal val knownSystems: List<KnownSystem> = listOf(
    known("megadrive", "Mega Drive", "genesis_plus_gx", "md, mdx, gen, smd, bin, zip, 7z",
        "genesis", "segamegadrive", "segagenesis", "md"),
    known("mastersystem", "Master System", "genesis_plus_gx", "sms, zip, 7z", "segamastersystem", "sms"),
    known("gamegear", "Game Gear", "genesis_plus_gx", "gg, zip, 7z", "segagamegear", "gg"),
    known("segacd", "Mega-CD", "genesis_plus_gx", "cue, chd, iso, m3u", "megacd", "segamegacd"),
    known("sega32x", "32X", "picodrive", "32x, zip, 7z", "32x"),
    known("saturn", "Saturn", "yabasanshiro", "cue, chd, iso, m3u", "segasaturn"),
    known("dreamcast", "Dreamcast", "flycast", "cdi, gdi, chd, cue, m3u", "segadreamcast", "dc"),
    known("nes", "Nintendo NES", "fceumm", "nes, zip, 7z", "famicom", "nintendoentertainmentsystem", "fc"),
    known("fds", "Famicom Disk System", "fceumm", "fds, zip, 7z", "famicomdisksystem"),
    known("snes", "Super Nintendo", "snes9x", "sfc, smc, zip, 7z", "superfamicom", "supernes", "sfc"),
    known("gb", "Game Boy", "gambatte", "gb, gbc, zip, 7z", "gameboy"),
    known("gbc", "Game Boy Color", "gambatte", "gbc, zip, 7z", "gameboycolor"),
    known("gba", "Game Boy Advance", "mgba", "gba, zip, 7z", "gameboyadvance"),
    known("n64", "Nintendo 64", "mupen64plus_next", "n64, v64, z64, zip, 7z", "nintendo64"),
    known("nds", "Nintendo DS", "melonds", "nds, zip, 7z", "nintendods", "ds"),
    known("pcengine", "PC Engine", "mednafen_pce_fast", "pce, zip, 7z", "turbografx16", "turbografx", "tg16", "pce"),
    known("pcenginecd", "PC Engine CD", "mednafen_pce_fast", "cue, chd, m3u", "turbografxcd", "tgcd", "pcecd"),
    known("psx", "PlayStation", "pcsx_rearmed", "cue, chd, pbp, m3u", "ps1", "playstation1", "sonyplaystation"),
    known("psp", "PSP", "ppsspp", "iso, cso, pbp, chd", "playstationportable"),
    known("fbneo", "Arcade (FBNeo)", "fbneo", "zip, 7z", "arcade", "finalburnneo", "fba"),
    known("mame", "MAME", "mame2003_plus", "zip, 7z", "mame2003", "mame2003plus"),
    known("neogeo", "Neo Geo", "fbneo", "zip, 7z", "snkneogeo"),
    known("ngp", "Neo Geo Pocket", "mednafen_ngp", "ngp, zip, 7z", "neogeopocket"),
    known("ngpc", "Neo Geo Pocket Color", "mednafen_ngp", "ngc, ngpc, zip, 7z", "neogeopocketcolor"),
    known("wonderswan", "WonderSwan", "mednafen_wswan", "ws, zip, 7z", "ws"),
    known("wonderswancolor", "WonderSwan Color", "mednafen_wswan", "wsc, zip, 7z", "wsc"),
    known("atari2600", "Atari 2600", "stella2014", "a26, bin, zip, 7z", "2600"),
    known("atari7800", "Atari 7800", "prosystem", "a78, bin, zip, 7z", "7800"),
    known("lynx", "Atari Lynx", "handy", "lnx, zip, 7z", "atarilynx"),
    known("msx", "MSX", "bluemsx", "rom, mx1, mx2, dsk, zip, 7z", "msx1", "msx2"),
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

