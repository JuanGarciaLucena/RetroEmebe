package com.emebesoft.retroemebe.ui.library

import com.emebesoft.retroemebe.Game
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.data.SystemInfo
import com.emebesoft.retroemebe.scraper.GameMetadata
import com.emebesoft.retroemebe.scraper.ScrapeStatus
import com.emebesoft.retroemebe.scraper.ScrapeTask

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
    val analysisError: String? = null,
    val scanError: String? = null,
    val actionError: String? = null,
    val scrape: ScrapeTask? = null,
    /** Side menu of the systems screen. */
    val settingsOpen: Boolean = false,
    val settingsError: String? = null,
    /** Wikipedia information by system id; systems without it are simply missing. */
    val systemInfo: Map<String, SystemInfo> = emptyMap(),
) {
    val active: GameSystem?
        get() = systems.firstOrNull { it.id == activeId } ?: systems.firstOrNull()

    val showStorageAction: Boolean get() = storageSupported && !canRead

    val canScrape: Boolean get() = canRead && active != null

    /** One line about a scan that runs in the background, or that failed there. */
    val scrapeNotice: String?
        get() = scrape?.let { task ->
            when (task.status) {
                ScrapeStatus.Running -> task.progress
                    ?.let { "Escaneando ${task.systemName} · ${it.processed} de ${it.total}" }
                    ?: "Escaneando ${task.systemName}…"
                ScrapeStatus.Stopping -> "Pausando el escaneo de ${task.systemName}…"
                ScrapeStatus.Failed ->
                    "El escaneo de ${task.systemName} ha fallado. Abre su scraper para ver el detalle."
                ScrapeStatus.Finished, ScrapeStatus.Paused -> null
            }
        }

    val scrapeFailed: Boolean get() = scrape?.status == ScrapeStatus.Failed

    /** Storage and folder analysis problems, shown on the systems screen. */
    val systemsMessage: String?
        get() = when {
            !storageSupported -> "Este APK lee carpetas de ROMs en Android 9 y 10."
            !canRead -> "Concede acceso al almacenamiento para leer tus ROMs."
            else -> analysisError
        }

    /** Problems reading or launching games, shown on the games screen. */
    val gamesMessage: String? get() = actionError ?: scanError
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
