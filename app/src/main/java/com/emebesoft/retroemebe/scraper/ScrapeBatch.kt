package com.emebesoft.retroemebe.scraper

import com.emebesoft.retroemebe.Game
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.data.scanGames
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

internal data class ScrapeProgress(
    val total: Int,
    val processed: Int = 0,
    val found: Int = 0,
    val missing: Int = 0,
    val currentGame: String? = null,
)

internal suspend fun scrapeConsole(
    system: GameSystem,
    platform: ScraperPlatform,
    store: ScraperStore,
    scraper: LibretroScraper,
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
        val result = if (cached != null && (cached.metadata != null || !retryMissing)) {
            if (cached.metadata != null) Outcome.Found else Outcome.Missing
        } else {
            scrapeGame(system, platform, store, scraper, game, mixed)
        }
        progress = progress.copy(
            processed = progress.processed + 1,
            found = progress.found + if (result == Outcome.Found) 1 else 0,
            missing = progress.missing + if (result == Outcome.Missing) 1 else 0,
        )
        onProgress(progress)
    }
}

private enum class Outcome { Found, Missing }

private suspend fun scrapeGame(
    system: GameSystem,
    platform: ScraperPlatform,
    store: ScraperStore,
    scraper: LibretroScraper,
    game: Game,
    mixed: Boolean,
): Outcome {
    if (!game.file.isFile || !game.file.canRead()) throw IOException("No se puede leer la ROM.")
    val version = game.file.romVersion()
    val match = scraper.findGame(platform, game, mixed)
    val cover = match?.artwork?.let { url -> store.cover(url) { scraper.cover(url) } }
    currentCoroutineContext().ensureActive()
    store.save(system, platform, game, version, match, cover)
    return if (match == null) Outcome.Missing else Outcome.Found
}
