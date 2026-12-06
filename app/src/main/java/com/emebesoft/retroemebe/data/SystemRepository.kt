package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextException
import com.emebesoft.retroemebe.model.checkUi
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.model.KnownSystem
import com.emebesoft.retroemebe.model.folderKey
import com.emebesoft.retroemebe.model.knownSystems
import com.emebesoft.retroemebe.model.parseExtensions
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

// One DataStore per file: the first time it brings over the old SharedPreferences "library".
private val Context.libraryStore: DataStore<Preferences> by preferencesDataStore(
    name = "library",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "library")) },
)

/**
 * The ROM folder, the systems found in it by the last analysis and the user's adjustments.
 * Publishes the resulting systems, sorted by name. An interface so ViewModel tests can use a fake.
 */
internal interface SystemRepository {
    val rootFolder: StateFlow<String?>
    val systems: StateFlow<List<GameSystem>>

    /** The system table's defaults for [key]. */
    fun defaults(key: String): KnownSystem?

    fun override(key: String): SystemOverride?

    /** Changes the ROM folder and forgets the systems of the previous one until it is analysed. */
    fun setRootFolder(path: String): Boolean

    /**
     * Looks for known system folders with games directly under the ROM folder and remembers them.
     * Blocking: call it off the main thread. [onFolder] runs before each folder, to allow cancelling.
     */
    fun analyze(onFolder: () -> Unit = {})

    /** Saves the user's adjustments for a system; null goes back to the defaults. */
    fun saveOverride(key: String, override: SystemOverride?): Boolean
}

/** [SystemRepository] kept on the TV (DataStore) and read from the ROM folder. */
internal class LocalSystemRepository(context: Context) : SystemRepository {
    private val preferences = CachedPreferences(context.applicationContext.libraryStore)

    private val _rootFolder = MutableStateFlow(preferences.current()[KEY_ROOT])
    override val rootFolder: StateFlow<String?> = _rootFolder.asStateFlow()

    @Volatile private var detected: List<DetectedFolder> = loadDetected()
    @Volatile private var overrides: Map<String, SystemOverride> = loadOverrides()

    private val _systems = MutableStateFlow(buildSystems())
    override val systems: StateFlow<List<GameSystem>> = _systems.asStateFlow()

    override fun defaults(key: String): KnownSystem? = knownSystems.firstOrNull { it.key == key }

    override fun override(key: String): SystemOverride? = overrides[key]

    override fun setRootFolder(path: String): Boolean {
        preferences.edit {
            it[KEY_ROOT] = path
            it.remove(KEY_DETECTED)
        }
        _rootFolder.value = path
        detected = emptyList()
        publish()
        return true
    }

    override fun analyze(onFolder: () -> Unit) {
        val path = _rootFolder.value ?: throw UiTextException(UiText.res(R.string.library_error_choose_root))
        val root = File(path)
        checkUi(root.isDirectory) { UiText.res(R.string.library_error_root_unavailable) }
        val folders = (root.listFiles() ?: throw UiTextException(UiText.res(R.string.library_error_root_read)))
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
        preferences.edit { it[KEY_DETECTED] = array.toString() }
        detected = found
        publish()
    }

    override fun saveOverride(key: String, override: SystemOverride?): Boolean {
        val updated = if (override == null) overrides - key else overrides + (key to override)
        val json = JSONObject()
        updated.forEach { (systemKey, value) ->
            json.put(systemKey, JSONObject().apply {
                value.name?.let { put("name", it) }
                value.core?.let { put("core", it) }
                value.extensions?.let { put("extensions", it.joinToString(", ")) }
            })
        }
        preferences.edit { it[KEY_OVERRIDES] = json.toString() }
        overrides = updated
        publish()
        return true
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
        val raw = preferences.current()[KEY_DETECTED] ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val entry = array.getJSONObject(index)
                DetectedFolder(entry.getString("key"), entry.getString("folder"))
            }
        }.getOrDefault(emptyList())
    }

    private fun loadOverrides(): Map<String, SystemOverride> {
        val raw = preferences.current()[KEY_OVERRIDES] ?: return emptyMap()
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
        val KEY_ROOT = stringPreferencesKey("rootFolder")
        val KEY_DETECTED = stringPreferencesKey("detected")
        val KEY_OVERRIDES = stringPreferencesKey("overrides")
    }
}
