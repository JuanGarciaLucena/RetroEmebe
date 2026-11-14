package com.emebesoft.retroemebe.ui.library

import com.emebesoft.retroemebe.Game
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.scraper.GameMetadata

/** Everything the library screen shows. */
internal data class LibraryState(
    val systems: List<GameSystem> = emptyList(),
    val activeId: String? = null,
    val games: List<Game> = emptyList(),
    val metadata: Map<String, GameMetadata> = emptyMap(),
    val selectedPath: String? = null,
    val loading: Boolean = false,
    val storageSupported: Boolean = true,
    val canRead: Boolean = false,
    val scanError: String? = null,
    val actionError: String? = null,
) {
    val active: GameSystem?
        get() = systems.firstOrNull { it.id == activeId } ?: systems.firstOrNull()

    val showStorageAction: Boolean get() = storageSupported && !canRead

    val canScrape: Boolean get() = canRead && active != null

    val message: String?
        get() = when {
            !storageSupported -> "Este APK lee carpetas de ROMs en Android 9 y 10."
            !canRead -> "Concede acceso al almacenamiento para leer tus ROMs."
            else -> actionError ?: scanError
        }
}

/** Everything the user, or another screen, can ask the library to do. */
internal sealed interface LibraryIntent {
    data class SelectSystem(val id: String) : LibraryIntent
    data class SelectGame(val path: String) : LibraryIntent
    data class Play(val game: Game) : LibraryIntent
    data object Refresh : LibraryIntent
    data object RequestStorage : LibraryIntent
    data class StoragePermissionResult(val granted: Boolean) : LibraryIntent
    data object ScrapeFinished : LibraryIntent
    data class SystemSaved(val id: String) : LibraryIntent
    data class SystemDeleted(val id: String) : LibraryIntent
}

/** One-off actions the UI must perform; they are not part of the state. */
internal sealed interface LibraryEffect {
    data object RequestStoragePermission : LibraryEffect
}
