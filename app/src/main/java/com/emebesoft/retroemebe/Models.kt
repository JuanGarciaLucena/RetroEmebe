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
    val manufacturer: String,
    /** First release; null for systems that are not a single machine, such as arcade. */
    val year: Int?,
    /** Title of the Spanish Wikipedia article. If it is wrong, the app searches by name. */
    val wikipediaTitle: String,
)

/** Folder names are compared without case, accents, spaces or symbols: "Mega Drive" == "megadrive". */
internal fun folderKey(name: String): String = normalizedName(name)

internal fun knownSystem(key: String): KnownSystem? = knownSystems.firstOrNull { it.key == key }

private fun known(
    key: String,
    name: String,
    core: String,
    extensions: String,
    manufacturer: String,
    year: Int?,
    wikipediaTitle: String,
    vararg folderNames: String,
) = KnownSystem(
    key = key,
    name = name,
    core = core,
    extensions = parseExtensions(extensions),
    folderNames = (folderNames.toList() + key + name).map(::folderKey).toSet(),
    manufacturer = manufacturer,
    year = year,
    wikipediaTitle = wikipediaTitle,
)

/** To recognise another folder name, add it at the end of the system's line. */
internal val knownSystems: List<KnownSystem> = listOf(
    known("megadrive", "Mega Drive", "genesis_plus_gx", "md, mdx, gen, smd, bin, zip, 7z",
        "Sega", 1988, "Mega_Drive", "genesis", "segamegadrive", "segagenesis", "md"),
    known("mastersystem", "Master System", "genesis_plus_gx", "sms, zip, 7z",
        "Sega", 1985, "Master_System", "segamastersystem", "sms"),
    known("gamegear", "Game Gear", "genesis_plus_gx", "gg, zip, 7z",
        "Sega", 1990, "Game_Gear", "segagamegear", "gg"),
    known("segacd", "Mega-CD", "genesis_plus_gx", "cue, chd, iso, m3u",
        "Sega", 1991, "Mega-CD", "megacd", "segamegacd"),
    known("sega32x", "32X", "picodrive", "32x, zip, 7z",
        "Sega", 1994, "Sega_32X", "32x"),
    known("saturn", "Saturn", "yabasanshiro", "cue, chd, iso, m3u",
        "Sega", 1994, "Sega_Saturn", "segasaturn"),
    known("dreamcast", "Dreamcast", "flycast", "cdi, gdi, chd, cue, m3u",
        "Sega", 1998, "Dreamcast", "segadreamcast", "dc"),
    known("nes", "Nintendo NES", "fceumm", "nes, zip, 7z",
        "Nintendo", 1983, "Nintendo_Entertainment_System", "famicom", "nintendoentertainmentsystem", "fc"),
    known("fds", "Famicom Disk System", "fceumm", "fds, zip, 7z",
        "Nintendo", 1986, "Famicom_Disk_System", "famicomdisksystem"),
    known("snes", "Super Nintendo", "snes9x", "sfc, smc, zip, 7z",
        "Nintendo", 1990, "Super_Nintendo_Entertainment_System", "superfamicom", "supernes", "sfc"),
    known("gb", "Game Boy", "gambatte", "gb, gbc, zip, 7z",
        "Nintendo", 1989, "Game_Boy", "gameboy"),
    known("gbc", "Game Boy Color", "gambatte", "gbc, zip, 7z",
        "Nintendo", 1998, "Game_Boy_Color", "gameboycolor"),
    known("gba", "Game Boy Advance", "mgba", "gba, zip, 7z",
        "Nintendo", 2001, "Game_Boy_Advance", "gameboyadvance"),
    known("n64", "Nintendo 64", "mupen64plus_next", "n64, v64, z64, zip, 7z",
        "Nintendo", 1996, "Nintendo_64", "nintendo64"),
    known("nds", "Nintendo DS", "melonds", "nds, zip, 7z",
        "Nintendo", 2004, "Nintendo_DS", "nintendods", "ds"),
    known("pcengine", "PC Engine", "mednafen_pce_fast", "pce, zip, 7z",
        "NEC", 1987, "PC_Engine", "turbografx16", "turbografx", "tg16", "pce"),
    known("pcenginecd", "PC Engine CD", "mednafen_pce_fast", "cue, chd, m3u",
        "NEC", 1988, "TurboGrafx-CD", "turbografxcd", "tgcd", "pcecd"),
    known("psx", "PlayStation", "pcsx_rearmed", "cue, chd, pbp, m3u",
        "Sony", 1994, "PlayStation", "ps1", "playstation1", "sonyplaystation"),
    known("psp", "PSP", "ppsspp", "iso, cso, pbp, chd",
        "Sony", 2004, "PlayStation_Portable", "playstationportable"),
    known("fbneo", "Arcade (FBNeo)", "fbneo", "zip, 7z",
        "Recreativas", null, "Videojuego_arcade", "arcade", "finalburnneo", "fba"),
    known("mame", "MAME", "mame2003_plus", "zip, 7z",
        "Recreativas", null, "MAME", "mame2003", "mame2003plus"),
    known("neogeo", "Neo Geo", "fbneo", "zip, 7z",
        "SNK", 1990, "Neo_Geo", "snkneogeo"),
    known("ngp", "Neo Geo Pocket", "mednafen_ngp", "ngp, zip, 7z",
        "SNK", 1998, "Neo_Geo_Pocket", "neogeopocket"),
    known("ngpc", "Neo Geo Pocket Color", "mednafen_ngp", "ngc, ngpc, zip, 7z",
        "SNK", 1999, "Neo_Geo_Pocket_Color", "neogeopocketcolor"),
    known("wonderswan", "WonderSwan", "mednafen_wswan", "ws, zip, 7z",
        "Bandai", 1999, "WonderSwan", "ws"),
    known("wonderswancolor", "WonderSwan Color", "mednafen_wswan", "wsc, zip, 7z",
        "Bandai", 2000, "WonderSwan_Color", "wsc"),
    known("atari2600", "Atari 2600", "stella2014", "a26, bin, zip, 7z",
        "Atari", 1977, "Atari_2600", "2600"),
    known("atari7800", "Atari 7800", "prosystem", "a78, bin, zip, 7z",
        "Atari", 1986, "Atari_7800", "7800"),
    known("lynx", "Atari Lynx", "handy", "lnx, zip, 7z",
        "Atari", 1989, "Atari_Lynx", "atarilynx"),
    known("msx", "MSX", "bluemsx", "rom, mx1, mx2, dsk, zip, 7z",
        "Microsoft y ASCII", 1983, "MSX", "msx1", "msx2"),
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

