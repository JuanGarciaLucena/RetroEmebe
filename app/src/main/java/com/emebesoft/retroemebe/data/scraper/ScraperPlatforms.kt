package com.emebesoft.retroemebe.data.scraper

import java.text.Normalizer
import java.util.Locale

internal data class ScraperPlatform(val name: String) {
    val isArcade: Boolean get() = name in setOf("FBNeo - Arcade Games", "MAME", "SNK - Neo Geo")

    fun forFile(extension: String, mixed: Boolean): ScraperPlatform {
        if (!mixed) return this
        return when {
            name == gameBoy && extension.equals("gbc", true) -> ScraperPlatform(gameBoyColor)
            name == nes && extension.equals("fds", true) -> ScraperPlatform(fds)
            name == pcEngine && extension.lowercase(Locale.ROOT) in setOf("cue", "chd", "iso", "m3u") ->
                ScraperPlatform(pcEngineCd)
            else -> this
        }
    }
}

private const val gameBoy = "Nintendo - Game Boy"
private const val gameBoyColor = "Nintendo - Game Boy Color"
private const val nes = "Nintendo - Nintendo Entertainment System"
private const val fds = "Nintendo - Family Computer Disk System"
private const val pcEngine = "NEC - PC Engine - TurboGrafx 16"
private const val pcEngineCd = "NEC - PC Engine CD - TurboGrafx-CD"

private val combiningMarks = Regex("\\p{M}+")
private val nonAlphanumeric = Regex("[^\\p{L}\\p{N}]+")

internal fun normalizedName(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(combiningMarks, "")
        .replace(nonAlphanumeric, "")

internal fun suggestedPlatform(systemName: String): ScraperPlatform? {
    val name = when (normalizedName(systemName)) {
        "megadrive", "segamegadrive", "genesis", "segagenesis" -> "Sega - Mega Drive - Genesis"
        "mastersystem", "segamastersystem" -> "Sega - Master System - Mark III"
        "nes", "nintendones", "nintendoentertainmentsystem", "famicom" -> nes
        "supernintendo", "snes", "superfamicom" -> "Nintendo - Super Nintendo Entertainment System"
        "gameboy", "gb", "gameboyandcolor" -> gameBoy
        "gameboycolor" -> if ('/' in systemName) gameBoy else gameBoyColor
        "gbc" -> gameBoyColor
        "gba", "gameboyadvance" -> "Nintendo - Game Boy Advance"
        "nintendo64", "n64" -> "Nintendo - Nintendo 64"
        "nintendods", "nds" -> "Nintendo - Nintendo DS"
        "gamegear", "segagamegear" -> "Sega - Game Gear"
        "pcengine", "turbografx16" -> pcEngine
        "pcenginecd", "turbografxcd" -> pcEngineCd
        "playstation", "sonyplaystation", "psx", "ps1" -> "Sony - PlayStation"
        "playstation2", "sonyplaystation2", "ps2" -> "Sony - PlayStation 2"
        "psp", "playstationportable" -> "Sony - PlayStation Portable"
        "arcade", "arcadefbneo", "fbneo" -> "FBNeo - Arcade Games"
        "mame" -> "MAME"
        "famicomdisksystem", "fds" -> fds
        "segacd", "megacd", "segamegacd" -> "Sega - Mega-CD - Sega CD"
        "sega32x", "32x" -> "Sega - 32X"
        "segasaturn", "saturn" -> "Sega - Saturn"
        "segadreamcast", "dreamcast" -> "Sega - Dreamcast"
        "atari2600" -> "Atari - 2600"
        "atari7800" -> "Atari - 7800"
        "atarilynx", "lynx" -> "Atari - Lynx"
        "neogeo", "snkneogeo" -> "SNK - Neo Geo"
        "neogeocd", "snkneogeocd" -> "SNK - Neo Geo CD"
        "ngp", "neogeopocket" -> "SNK - Neo Geo Pocket"
        "ngpc", "neogeopocketcolor" -> "SNK - Neo Geo Pocket Color"
        "wonderswan" -> "Bandai - WonderSwan"
        "wonderswancolor" -> "Bandai - WonderSwan Color"
        "msx" -> "Microsoft - MSX"
        else -> return null
    }
    return ScraperPlatform(name)
}
