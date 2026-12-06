package com.emebesoft.retroemebe.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * A DataStore with an in-memory copy, for settings that the app reads synchronously (the ROM
 * folder, the controller settings…). The copy is read once, the first time it is needed, which
 * also runs the migration from the old SharedPreferences, like SharedPreferences used to do.
 *
 * Changes update the copy at once and are saved in the background, one after another in the
 * order they were made. Each one is applied on top of what is saved, so a failed read can never
 * make a later change overwrite the file with a blank copy.
 */
internal class CachedPreferences(private val store: DataStore<Preferences>) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val pending = Channel<(MutablePreferences) -> Unit>(Channel.UNLIMITED)
    @Volatile private var snapshot: Preferences? = null

    init {
        scope.launch {
            for (change in pending) {
                try {
                    store.updateData { saved -> saved.toMutablePreferences().apply(change).toPreferences() }
                } catch (_: IOException) {
                    // Kept in memory for this session; the file stays as it was.
                }
            }
        }
    }

    fun current(): Preferences = snapshot ?: synchronized(lock) {
        snapshot ?: runBlocking {
            try {
                store.data.first().also { snapshot = it }
            } catch (_: IOException) {
                // Not kept: the next read tries the file again.
                emptyPreferences()
            }
        }
    }

    fun edit(change: (MutablePreferences) -> Unit) {
        synchronized(lock) {
            snapshot = current().toMutablePreferences().apply(change).toPreferences()
            pending.trySend(change)
        }
    }
}
