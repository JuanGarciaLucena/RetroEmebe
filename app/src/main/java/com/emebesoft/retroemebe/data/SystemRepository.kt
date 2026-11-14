package com.emebesoft.retroemebe.data

import android.content.Context
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.parseExtensions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Persists the configured systems and publishes every change. */
internal class SystemRepository(context: Context) {
    private val preferences = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val _systems = MutableStateFlow(load())
    val systems: StateFlow<List<GameSystem>> = _systems.asStateFlow()

    /** Adds the system, or replaces the one with the same id. */
    fun upsert(system: GameSystem): Boolean {
        val current = _systems.value
        val updated = if (current.any { it.id == system.id }) {
            current.map { if (it.id == system.id) system else it }
        } else {
            current + system
        }
        return save(updated)
    }

    fun remove(id: String): Boolean = save(_systems.value.filterNot { it.id == id })

    private fun load(): List<GameSystem> {
        val raw = preferences.getString("systems", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val entry = array.getJSONObject(index)
                GameSystem(
                    id = entry.getString("id"),
                    name = entry.getString("name"),
                    folder = entry.getString("folder"),
                    extensions = parseExtensions(entry.getString("extensions")),
                    core = entry.getString("core"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun save(systems: List<GameSystem>): Boolean {
        val entries = JSONArray()
        systems.forEach { system ->
            entries.put(
                JSONObject()
                    .put("id", system.id)
                    .put("name", system.name)
                    .put("folder", system.folder)
                    .put("extensions", system.extensions.joinToString(", "))
                    .put("core", system.core),
            )
        }
        val saved = preferences.edit().putString("systems", entries.toString()).commit()
        if (saved) _systems.value = systems
        return saved
    }
}
