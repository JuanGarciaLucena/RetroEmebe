package com.emebesoft.retroemebe.data.retroarch

import com.emebesoft.retroemebe.data.sharedStorage
import com.emebesoft.retroemebe.BuildConfig
import com.emebesoft.retroemebe.model.GameSystem
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Which core RetroArch itself uses for each system: the core that actually worked when the user
 * opened a game there. An interface so ViewModel tests can use a fake.
 */
internal interface RetroArchCores {
    /**
     * Core name (such as "snes9x2005") by system id, from the most recent game of each system.
     * Blocking: reads files, call it off the main thread. Systems never played in RetroArch are missing.
     */
    fun detect(systems: List<GameSystem>): Map<String, String>
}

/** [RetroArchCores] read from RetroArch's history of opened games on the TV (content_history.lpl). */
internal class RetroArchHistoryCores : RetroArchCores {

    override fun detect(systems: List<GameSystem>): Map<String, String> {
        // Versions that do not read RetroArch's files use the cores of the system table.
        if (!BuildConfig.RETROARCH_CONFIG) return emptyMap()
        val found = mutableMapOf<String, String>()
        for (history in historyFiles()) {
            val items = runCatching { JSONObject(history.readText()).optJSONArray("items") }.getOrNull() ?: continue
            // The history lists the most recent game first.
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val core = coreName(item.optString("core_path")) ?: continue
                val system = systemOf(item.optString("path"), systems) ?: continue
                found.putIfAbsent(system.id, core)
            }
        }
        return found
    }

    /** Every history file that exists, for every RetroArch build. */
    private fun historyFiles(): List<File> {
        val storage = sharedStorage()
        val candidates = mutableListOf<File>()
        for (packageName in retroPackages) {
            val files = File(storage, "Android/data/$packageName/files")
            val config = readConfig(File(files, "retroarch.cfg"))
            config["content_history_path"]?.let(::absolute)?.let { candidates += File(it) }
            config["playlist_directory"]?.let(::absolute)?.let { candidates += File(it, HISTORY) }
            candidates += File(files, "playlists/$HISTORY")
        }
        val shared = File(storage, "RetroArch")
        readConfig(File(shared, "retroarch.cfg"))["playlist_directory"]?.let(::absolute)
            ?.let { candidates += File(it, HISTORY) }
        candidates += File(shared, "playlists/$HISTORY")
        return candidates.distinctBy { it.absolutePath }.filter { it.isFile && it.canRead() }
    }

    /** Lines like: playlist_directory = "/storage/emulated/0/RetroArch/playlists" */
    private fun readConfig(file: File): Map<String, String> {
        if (!file.isFile || !file.canRead()) return emptyMap()
        return runCatching {
            file.readLines().mapNotNull { line ->
                val match = configLine.matchEntire(line.trim()) ?: return@mapNotNull null
                match.groupValues[1] to match.groupValues[2]
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    /** RetroArch also writes "default" or paths relative to its own folders (":/", "~/"); those are skipped. */
    private fun absolute(path: String): String? = path.takeIf { it.startsWith('/') }

    /** "/data/user/0/com.retroarch/cores/snes9x2005_libretro_android.so" -> "snes9x2005" */
    private fun coreName(corePath: String): String? {
        if (corePath.isBlank() || corePath.equals("DETECT", ignoreCase = true)) return null
        val name = File(corePath).name.removeSuffix(".so").removeSuffix("_android").removeSuffix("_libretro")
        return name.takeIf { it.isNotBlank() }
    }

    /**
     * The system whose folder holds the game. Paths of games inside archives look like
     * "…/snes/Game.7z#Game.sfc"; if the folder does not match (another mount point for the
     * same USB), the extension decides when only one system uses it.
     */
    private fun systemOf(path: String, systems: List<GameSystem>): GameSystem? {
        if (path.isBlank()) return null
        val file = path.substringBefore('#')
        systems.firstOrNull { file.startsWith(it.folder.trimEnd('/') + "/") }?.let { return it }
        val extension = path.substringAfterLast('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension.isEmpty() || extension in archiveExtensions) return null
        return systems.filter { extension in it.extensions }.singleOrNull()
    }

    private companion object {
        const val HISTORY = "content_history.lpl"
        val configLine = Regex("""^([A-Za-z0-9_]+)\s*=\s*"(.*)"$""")
        val archiveExtensions = setOf("zip", "7z")
    }
}
