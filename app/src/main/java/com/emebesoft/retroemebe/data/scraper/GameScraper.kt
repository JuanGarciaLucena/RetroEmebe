package com.emebesoft.retroemebe.data.scraper

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem

/** What a scraper found for one game, and which source answered (saved with the record). */
internal data class ScrapeResult(val game: LibretroGame?, val source: String)

/** Where the scan looks games up. */
internal interface GameScraper {
    /** The source this scraper prefers: records saved by another one are looked up again. */
    val source: String

    /** Set when the scan had to change course, for example ScreenScraper's quota ran out. */
    val notice: UiText?

    suspend fun findGame(system: GameSystem, platform: ScraperPlatform, game: Game, mixed: Boolean): ScrapeResult

    suspend fun cover(url: String): ByteArray?
}

internal const val SOURCE_LIBRETRO = "libretro"
internal const val SOURCE_SCREENSCRAPER = "screenscraper"

/** Libretro's open database and thumbnails: no account needed, but no synopses. */
internal class LibretroSource(private val libretro: LibretroScraper = LibretroScraper()) : GameScraper {
    override val source = SOURCE_LIBRETRO
    override val notice: UiText? = null

    override suspend fun findGame(system: GameSystem, platform: ScraperPlatform, game: Game, mixed: Boolean) =
        ScrapeResult(libretro.findGame(platform, game, mixed), SOURCE_LIBRETRO)

    override suspend fun cover(url: String): ByteArray? = libretro.cover(url)
}

/**
 * ScreenScraper first; Libretro for the games it does not know. When ScreenScraper stops
 * answering for the day, the rest of the scan goes on with Libretro and those games are
 * asked to ScreenScraper again on the next scan.
 */
internal class ScreenScraperSource(
    private val client: ScreenScraperClient,
    private val libretro: LibretroScraper = LibretroScraper(),
) : GameScraper {
    override val source = SOURCE_SCREENSCRAPER
    private var currentNotice: UiText? = null
    override val notice: UiText? get() = currentNotice
    private var available = true

    override suspend fun findGame(system: GameSystem, platform: ScraperPlatform, game: Game, mixed: Boolean): ScrapeResult {
        if (available) {
            try {
                val found = client.findGame(system, game, platform.isArcade)
                if (found != null) return ScrapeResult(found, SOURCE_SCREENSCRAPER)
                // Asked to ScreenScraper and not there: remembered as such, so it is not asked every scan.
                return ScrapeResult(libretro.findGame(platform, game, mixed), SOURCE_SCREENSCRAPER)
            } catch (unavailable: ScreenScraperUnavailable) {
                available = false
                currentNotice = UiText.res(R.string.scraper_notice_fallback, unavailable.text)
            } catch (_: ScraperException) {
                // A one-off failure for this game: Libretro now, ScreenScraper again next scan.
            } catch (_: java.io.IOException) {
                // Network hiccup: same as above.
            }
        }
        return ScrapeResult(libretro.findGame(platform, game, mixed), SOURCE_LIBRETRO)
    }

    override suspend fun cover(url: String): ByteArray? =
        if (url.contains("screenscraper.fr")) client.cover(url) else libretro.cover(url)
}
