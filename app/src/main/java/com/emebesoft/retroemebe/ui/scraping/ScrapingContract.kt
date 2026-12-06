package com.emebesoft.retroemebe.ui.scraping

import androidx.annotation.StringRes
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.data.scraper.ScrapeProgress
import com.emebesoft.retroemebe.data.scraper.ScrapeStatus
import com.emebesoft.retroemebe.data.scraper.ScrapeTask
import com.emebesoft.retroemebe.data.scraper.ScraperPlatform

/** Everything the scraper screen shows. [task] is whatever scan the app is running or last ran. */
internal data class ScrapingState(
    val system: GameSystem? = null,
    val platform: ScraperPlatform? = null,
    val choosingPlatform: Boolean = false,
    val platforms: List<ScraperPlatform> = emptyList(),
    val loadingPlatforms: Boolean = false,
    val task: ScrapeTask? = null,
    /** Technical detail (stack trace) of an error, shown below its message. */
    val error: String? = null,
    /** What went wrong, for the user. */
    val errorText: UiText? = null,
    /** ScreenScraper is set up in the settings, so scans use it first. */
    val usesScreenScraper: Boolean = false,
) {
    /** The scan of this screen's system, if the last one was. */
    val ownTask: ScrapeTask? get() = task?.takeIf { it.systemId == system?.id }

    val running: Boolean get() = ownTask?.isActive == true

    val stopping: Boolean get() = ownTask?.status == ScrapeStatus.Stopping

    /** A scan of another system that blocks starting a new one. */
    val busyElsewhere: ScrapeTask? get() = task?.takeIf { it.isActive && it.systemId != system?.id }

    val progress: ScrapeProgress? get() = ownTask?.progress

    @get:StringRes
    val status: Int?
        get() = when (ownTask?.status) {
            ScrapeStatus.Running -> if (progress == null) R.string.scraping_status_reading else R.string.scraping_status_running
            ScrapeStatus.Stopping -> R.string.scraping_status_stopping
            ScrapeStatus.Paused -> R.string.scraping_status_paused
            ScrapeStatus.Finished ->
                if (progress?.total == 0) R.string.scraping_status_no_roms else R.string.scraping_status_finished
            ScrapeStatus.Failed, null -> null
        }

    /** The error to show, from loading platforms or from this system's failed scan. */
    val dialogError: ScrapingError?
        get() = if (error != null || errorText != null) ScrapingError(errorText, error)
        else ownTask?.takeIf { it.status == ScrapeStatus.Failed }?.let { ScrapingError(it.errorText, it.error) }
}

/** An error for the dialog: what happened, for the user, and below it the technical detail. */
internal data class ScrapingError(val message: UiText?, val details: String?)

internal sealed interface ScrapingIntent {
    data class Open(val systemId: String) : ScrapingIntent
    data object ChoosePlatform : ScrapingIntent
    data class SelectPlatform(val platform: ScraperPlatform) : ScrapingIntent
    data class Start(val retryMissing: Boolean) : ScrapingIntent
    data object Stop : ScrapingIntent
    data object Back : ScrapingIntent
    /** Leaves the screen; a running scan continues in the background. */
    data object Close : ScrapingIntent
    data object DismissError : ScrapingIntent
}

internal sealed interface ScrapingEffect {
    data object Closed : ScrapingEffect
}
