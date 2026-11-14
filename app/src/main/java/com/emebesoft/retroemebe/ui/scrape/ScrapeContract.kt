package com.emebesoft.retroemebe.ui.scrape

import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.scraper.ScrapeProgress
import com.emebesoft.retroemebe.scraper.ScrapeStatus
import com.emebesoft.retroemebe.scraper.ScrapeTask
import com.emebesoft.retroemebe.scraper.ScraperPlatform

/** Everything the scraper screen shows. [task] is whatever scan the app is running or last ran. */
internal data class ScrapeState(
    val system: GameSystem? = null,
    val platform: ScraperPlatform? = null,
    val choosingPlatform: Boolean = false,
    val platforms: List<ScraperPlatform> = emptyList(),
    val loadingPlatforms: Boolean = false,
    val task: ScrapeTask? = null,
    val error: String? = null,
) {
    /** The scan of this screen's system, if the last one was. */
    val ownTask: ScrapeTask? get() = task?.takeIf { it.systemId == system?.id }

    val running: Boolean get() = ownTask?.isActive == true

    val stopping: Boolean get() = ownTask?.status == ScrapeStatus.Stopping

    /** A scan of another system that blocks starting a new one. */
    val busyElsewhere: ScrapeTask? get() = task?.takeIf { it.isActive && it.systemId != system?.id }

    val progress: ScrapeProgress? get() = ownTask?.progress

    val status: String?
        get() = when (ownTask?.status) {
            ScrapeStatus.Running -> if (progress == null) "Leyendo la carpeta de ROMs…" else "Escaneando…"
            ScrapeStatus.Stopping -> "Pausando el escaneo…"
            ScrapeStatus.Paused -> "Escaneo pausado. Las fichas guardadas se conservan."
            ScrapeStatus.Finished ->
                if (progress?.total == 0) "La carpeta no tiene ROMs para escanear." else "Escaneo terminado."
            ScrapeStatus.Failed, null -> null
        }

    /** Stack trace to show, from loading platforms or from this system's failed scan. */
    val dialogError: String?
        get() = error ?: ownTask?.takeIf { it.status == ScrapeStatus.Failed }?.error
}

internal sealed interface ScrapeIntent {
    data class Open(val systemId: String) : ScrapeIntent
    data object ChoosePlatform : ScrapeIntent
    data class SelectPlatform(val platform: ScraperPlatform) : ScrapeIntent
    data class Start(val retryMissing: Boolean) : ScrapeIntent
    data object Stop : ScrapeIntent
    data object Back : ScrapeIntent
    /** Leaves the screen; a running scan continues in the background. */
    data object Close : ScrapeIntent
    data object DismissError : ScrapeIntent
}

internal sealed interface ScrapeEffect {
    data object Closed : ScrapeEffect
}
