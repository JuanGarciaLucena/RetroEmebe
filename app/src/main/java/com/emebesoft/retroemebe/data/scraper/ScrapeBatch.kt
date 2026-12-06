package com.emebesoft.retroemebe.data.scraper

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextIOException
import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.data.scanGames
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class ScrapeProgress(
    val total: Int,
    val processed: Int = 0,
    val found: Int = 0,
    val missing: Int = 0,
    val currentGame: String? = null,
    /** Something worth telling about the scan, such as ScreenScraper's quota running out. */
    val notice: UiText? = null,
)

internal suspend fun scrapeConsole(
    system: GameSystem,
    platform: ScraperPlatform,
    store: ScraperStore,
    scraper: GameScraper,
    retryMissing: Boolean,
    onProgress: (ScrapeProgress) -> Unit,
) {
    val coroutine = currentCoroutineContext()
    val games = scanGames(system) {
        coroutine.ensureActive()
    }
    var progress = ScrapeProgress(games.size)
    onProgress(progress)
    val mixed = store.useDefaultPlatform(system)

    for (game in games) {
        coroutine.ensureActive()
        onProgress(progress.copy(currentGame = game.title))
        val cached = store.lookup(system, platform, game)
            // A record from another source (Libretro, when ScreenScraper is set up) is looked up again.
            ?.takeIf { it.source == scraper.source }
        val result = if (cached != null && (cached.metadata != null || !retryMissing)) {
            if (cached.metadata != null) Outcome.Found else Outcome.Missing
        } else {
            scrapeGame(system, platform, store, scraper, game, mixed)
        }
        progress = progress.copy(
            processed = progress.processed + 1,
            found = progress.found + if (result == Outcome.Found) 1 else 0,
            missing = progress.missing + if (result == Outcome.Missing) 1 else 0,
            notice = scraper.notice,
        )
        onProgress(progress)
    }
}

private enum class Outcome { Found, Missing }

private suspend fun scrapeGame(
    system: GameSystem,
    platform: ScraperPlatform,
    store: ScraperStore,
    scraper: GameScraper,
    game: Game,
    mixed: Boolean,
): Outcome {
    if (!game.file.isFile || !game.file.canRead()) throw UiTextIOException(UiText.res(R.string.scraper_error_rom_unreadable))
    val version = game.file.romVersion()
    val result = scraper.findGame(system, platform, game, mixed)
    val match = result.game
    // A cover that fails to download does not lose the rest of the record.
    val cover = match?.artwork?.let { url -> runCatching { store.cover(url) { scraper.cover(url) } }.getOrNull() }
    currentCoroutineContext().ensureActive()
    store.save(system, platform, game, version, match, cover, result.source)
    return if (match == null) Outcome.Missing else Outcome.Found
}
