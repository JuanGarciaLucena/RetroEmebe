package com.emebesoft.retroemebe.testing

import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.model.KnownSystem
import com.emebesoft.retroemebe.data.retroarch.RetroArchCores
import com.emebesoft.retroemebe.data.SystemOverride
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.model.knownSystem
import kotlinx.coroutines.flow.MutableStateFlow

/** A system as the analysis would publish it, with the defaults of the system table. */
internal fun detectedSystem(key: String, folder: String = "/roms/$key"): GameSystem {
    val known = checkNotNull(knownSystem(key)) { "unknown system $key" }
    return GameSystem(known.key, known.name, folder, known.extensions, known.core)
}

/** Keeps everything in memory and remembers what was saved. */
internal class FakeSystemRepository(
    systems: List<GameSystem> = emptyList(),
    rootFolder: String? = "/roms",
    overrides: Map<String, SystemOverride> = emptyMap(),
) : SystemRepository {
    override val rootFolder = MutableStateFlow(rootFolder)
    override val systems = MutableStateFlow(systems)
    val overrides = overrides.toMutableMap()

    /** What saveOverride answers; false simulates a storage failure. */
    var saveSucceeds = true
    val savedOverrides = mutableListOf<Pair<String, SystemOverride?>>()
    var analyzed = 0

    override fun defaults(key: String): KnownSystem? = knownSystem(key)

    override fun override(key: String): SystemOverride? = overrides[key]

    override fun setRootFolder(path: String): Boolean {
        rootFolder.value = path
        systems.value = emptyList()
        return true
    }

    override fun analyze(onFolder: () -> Unit) {
        analyzed++
    }

    override fun saveOverride(key: String, override: SystemOverride?): Boolean {
        savedOverrides += key to override
        if (!saveSucceeds) return false
        if (override == null) overrides.remove(key) else overrides[key] = override
        return true
    }
}

/** RetroArch's history, given by the test. */
internal class FakeRetroArchCores(private val cores: Map<String, String> = emptyMap()) : RetroArchCores {
    override fun detect(systems: List<GameSystem>): Map<String, String> =
        cores.filterKeys { id -> systems.any { it.id == id } }
}
