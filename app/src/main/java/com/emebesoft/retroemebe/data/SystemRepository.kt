package com.emebesoft.retroemebe.data

import android.content.Context
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.KnownSystem
import com.emebesoft.retroemebe.folderKey
import com.emebesoft.retroemebe.knownSystems
import com.emebesoft.retroemebe.parseExtensions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** User changes to a detected system. A null field keeps the default from [knownSystems]. */
internal data class SystemOverride(
    val name: String? = null,
    val core: String? = null,
    val extensions: Set<String>? = null,
)

private data class DetectedFolder(val key: String, val folder: String)

/**
 * The ROM folder, the systems found in it by the last analysis and the user's adjustments.
 * Publishes the resulting systems, sorted by name.
 */
internal class SystemRepository(context: Context) {
    private val preferences = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    private val _rootFolder = MutableStateFlow(preferences.getString(KEY_ROOT, null))
    val rootFolder: StateFlow<String?> = _rootFolder.asStateFlow()

    @Volatile private var detected: List<DetectedFolder> = loadDetected()
    @Volatile private var overrides: Map<String, SystemOverride> = loadOverrides()

    private val _systems = MutableStateFlow(buildSystems())
    val systems: StateFlow<List<GameSystem>> = _systems.asStateFlow()

    fun defaults(key: String): KnownSystem? = knownSystems.firstOrNull { it.key == key }

    fun override(key: String): SystemOverride? = overrides[key]

    /** Changes the ROM folder and forgets the systems of the previous one until it is analysed. */
    fun setRootFolder(path: String): Boolean {
        val saved = preferences.edit().putString(KEY_ROOT, path).remove(KEY_DETECTED).commit()
        if (saved) {
            _rootFolder.value = path
            detected = emptyList()
            publish()
        }
        return saved
    }

    /**
     * Looks for known system folders with games directly under the ROM folder and remembers them.
     * Blocking: call it off the main thread. [onFolder] runs before each folder, to allow cancelling.
     */
    fun analyze(onFolder: () -> Unit = {}) {
        val path = checkNotNull(_rootFolder.value) { "Elige primero la carpeta de ROMs." }
        val root = File(path)
        check(root.isDirectory) { "La carpeta de ROMs no está disponible. Revisa la ruta o reconecta el USB." }
        val folders = checkNotNull(root.listFiles()) { "No se pudo leer la carpeta de ROMs." }
            .filter { it.isDirectory && !it.isHidden }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
        val found = mutableListOf<DetectedFolder>()
        for (folder in folders) {
            onFolder()
            val key = folderKey(folder.name)
            val system = knownSystems.firstOrNull { key in it.folderNames } ?: continue
            // Two folders for the same system (megadrive and genesis): the first one with games wins.
            if (found.any { it.key == system.key }) continue
            val extensions = overrides[system.key]?.extensions ?: system.extensions
            if (hasGames(folder, extensions)) found += DetectedFolder(system.key, folder.absolutePath)
        }
        val array = JSONArray()
        found.forEach { array.put(JSONObject().put("key", it.key).put("folder", it.folder)) }
        check(preferences.edit().putString(KEY_DETECTED, array.toString()).commit()) {
            "No se pudo guardar el resultado del análisis."
        }
        detected = found
        publish()
    }

    /** Saves the user's adjustments for a system; null goes back to the defaults. */
    fun saveOverride(key: String, override: SystemOverride?): Boolean {
        val updated = if (override == null) overrides - key else overrides + (key to override)
        val json = JSONObject()
        updated.forEach { (systemKey, value) ->
            json.put(systemKey, JSONObject().apply {
                value.name?.let { put("name", it) }
                value.core?.let { put("core", it) }
                value.extensions?.let { put("extensions", it.joinToString(", ")) }
            })
        }
        val saved = preferences.edit().putString(KEY_OVERRIDES, json.toString()).commit()
        if (saved) {
            overrides = updated
            publish()
        }
        return saved
    }

    private fun publish() {
        _systems.value = buildSystems()
    }

    private fun buildSystems(): List<GameSystem> = detected.mapNotNull { found ->
        val system = defaults(found.key) ?: return@mapNotNull null
        val override = overrides[found.key]
        GameSystem(
            id = system.key,
            name = override?.name ?: system.name,
            folder = found.folder,
            extensions = override?.extensions ?: system.extensions,
            core = override?.core ?: system.core,
        )
    }.sortedBy { it.name.lowercase(Locale.ROOT) }

    private fun loadDetected(): List<DetectedFolder> {
        val raw = preferences.getString(KEY_DETECTED, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val entry = array.getJSONObject(index)
                DetectedFolder(entry.getString("key"), entry.getString("folder"))
            }
        }.getOrDefault(emptyList())
    }

    private fun loadOverrides(): Map<String, SystemOverride> {
        val raw = preferences.getString(KEY_OVERRIDES, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            json.keys().asSequence().associateWith { key ->
                val entry = json.getJSONObject(key)
                SystemOverride(
                    name = entry.optString("name").takeIf { it.isNotBlank() },
                    core = entry.optString("core").takeIf { it.isNotBlank() },
                    extensions = entry.optString("extensions").takeIf { it.isNotBlank() }
                        ?.let(::parseExtensions),
                )
            }
        }.getOrDefault(emptyMap())
    }

    private companion object {
        const val KEY_ROOT = "rootFolder"
        const val KEY_DETECTED = "detected"
        const val KEY_OVERRIDES = "overrides"
    }
}
