package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.Game
import com.emebesoft.retroemebe.GameSystem
import java.io.File
import java.util.Locale

/** Reads the ROM folder of a system. */
internal class GameScanner {
    fun scan(system: GameSystem): List<Game> = scanGames(system)
}

// Folders created by Windows, macOS or Android on removable drives; they never contain ROMs.
private val systemDirectories = setOf(
    "system volume information", "\$recycle.bin", "recycler", "lost.dir", "found.000",
    ".trashes", ".spotlight-v100", ".fseventsd",
)

internal fun scanGames(system: GameSystem, onDirectory: ((File) -> Unit)? = null): List<Game> {
    val root = File(system.folder)
    check(root.isDirectory) { "La carpeta no está disponible. Revisa la ruta o reconecta el USB." }
    check(root.canRead()) { "RetroEmebe no tiene permiso para leer esta carpeta." }

    val visited = mutableSetOf<String>()
    val directories = ArrayDeque<File>()
    directories.add(root)
    val games = mutableListOf<Game>()
    while (directories.isNotEmpty()) {
        val directory = directories.removeFirst()
        onDirectory?.invoke(directory)
        if (!visited.add(directory.canonicalPath)) continue
        val files = directory.listFiles()
        if (files == null) {
            check(directory != root) { "No se pudo leer la carpeta." }
            // An unreadable subfolder is skipped, as in the library; a vanished root means the USB was removed.
            check(root.isDirectory) { "La carpeta ya no está disponible. ¿Se ha desconectado el USB?" }
            continue
        }
        for (file in files) {
            if (file.isHidden) continue
            if (file.isDirectory) {
                if (file.name.lowercase(Locale.ROOT) !in systemDirectories) directories.add(file)
            } else if (file.isFile && file.extension.lowercase(Locale.ROOT) in system.extensions) {
                games.add(Game(file))
            }
        }
    }

    return games.sortedWith(compareBy({ it.title.lowercase(Locale.ROOT) }, { it.file.path }))
}

/** True as soon as one file with a matching extension is found, looking into subfolders too. */
internal fun hasGames(root: File, extensions: Set<String>): Boolean {
    val visited = mutableSetOf<String>()
    val directories = ArrayDeque<File>()
    directories.add(root)
    while (directories.isNotEmpty()) {
        val directory = directories.removeFirst()
        if (!visited.add(directory.canonicalPath)) continue
        for (file in directory.listFiles().orEmpty()) {
            if (file.isHidden) continue
            if (file.isDirectory) {
                if (file.name.lowercase(Locale.ROOT) !in systemDirectories) directories.add(file)
            } else if (file.extension.lowercase(Locale.ROOT) in extensions && file.isFile) {
                return true
            }
        }
    }
    return false
}
