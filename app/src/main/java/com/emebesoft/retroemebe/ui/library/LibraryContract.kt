package com.emebesoft.retroemebe.ui.library

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.BuildConfig
import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.data.SystemInfo
import com.emebesoft.retroemebe.data.scraper.GameMetadata
import com.emebesoft.retroemebe.data.scraper.ScrapeStatus
import com.emebesoft.retroemebe.data.scraper.ScrapeTask

/** Everything the library screen shows. [games] are already in alphabetical order. */
internal data class LibraryState(
    val rootFolder: String? = null,
    val analyzing: Boolean = false,
    val systems: List<GameSystem> = emptyList(),
    val activeId: String? = null,
    val games: List<Game> = emptyList(),
    val metadata: Map<String, GameMetadata> = emptyMap(),
    val selectedPath: String? = null,
    val loading: Boolean = false,
    val storageSupported: Boolean = true,
    val canRead: Boolean = false,
    val analysisError: UiText? = null,
    val scanError: UiText? = null,
    val actionError: UiText? = null,
    val scrape: ScrapeTask? = null,
    /** Side menu of the systems screen. */
    val settingsOpen: Boolean = false,
    val settingsError: UiText? = null,
    /** Wikipedia information by system id; systems without it are simply missing. */
    val systemInfo: Map<String, SystemInfo> = emptyMap(),
) {
    val active: GameSystem?
        get() = systems.firstOrNull { it.id == activeId } ?: systems.firstOrNull()

    val showStorageAction: Boolean get() = storageSupported && !canRead

    /** The Google Play version has no scraper. */
    val canScrape: Boolean get() = BuildConfig.SCRAPER && canRead && active != null

    /** One line about a scan that runs in the background, or that failed there. */
    val scrapeNotice: UiText?
        get() = scrape?.let { task ->
            when (task.status) {
                ScrapeStatus.Running -> task.progress
                    ?.let { UiText.res(R.string.library_scraping_progress, task.systemName, it.processed, it.total) }
                    ?: UiText.res(R.string.library_scraping, task.systemName)
                ScrapeStatus.Stopping -> UiText.res(R.string.library_scraping_pausing, task.systemName)
                ScrapeStatus.Failed -> UiText.res(R.string.library_scraping_failed, task.systemName)
                ScrapeStatus.Finished, ScrapeStatus.Paused -> null
            }
        }

    val scrapeFailed: Boolean get() = scrape?.status == ScrapeStatus.Failed

    /** Storage and folder analysis problems, shown on the systems screen. */
    val systemsMessage: UiText?
        get() = when {
            !storageSupported -> UiText.res(R.string.library_storage_unsupported)
            !canRead && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R ->
                UiText.res(R.string.library_storage_all_files)
            !canRead -> UiText.res(R.string.library_storage_permission)
            else -> analysisError
        }

    /** Problems reading or launching games, shown on the games screen. */
    val gamesMessage: UiText? get() = actionError ?: scanError
}

/** Everything the user, or another screen, can ask the library to do. */
internal sealed interface LibraryIntent {
    data class SelectSystem(val id: String) : LibraryIntent
    data class SelectGame(val path: String) : LibraryIntent
    data class Play(val game: Game) : LibraryIntent
    /** Analyses the ROM folder again and reloads the games of the active system. */
    data object Refresh : LibraryIntent
    /** Reads the games of the active system again, without analysing the whole ROM folder. */
    data object ReloadGames : LibraryIntent
    data object RequestStorage : LibraryIntent
    data class StoragePermissionResult(val granted: Boolean) : LibraryIntent
    data object ScrapeFinished : LibraryIntent
    data class SetRootFolder(val path: String) : LibraryIntent
    data class SystemSaved(val id: String) : LibraryIntent
    data object OpenSettings : LibraryIntent
    data object CloseSettings : LibraryIntent
    data object OpenDeviceSettings : LibraryIntent
}

/** One-off actions the UI must perform; they are not part of the state. */
internal sealed interface LibraryEffect {
    data object RequestStoragePermission : LibraryEffect
}
