package com.emebesoft.retroemebe.data.pc

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

/** The last PC connection used. */
internal data class PcConnection(
    val host: String = "",
    val share: String = "",
    val user: String = "",
    val password: String = "",
)

// Brings over, the first time, what was saved in the old SharedPreferences "pc-share".
private val Context.pcShareStore: DataStore<Preferences> by preferencesDataStore(
    name = "pc-share",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "pc-share")) },
)

/** Last connection used, and the ROM folder access granted through Android's folder picker. */
internal class PcShareSettings(context: Context) {
    private val context = context.applicationContext
    // Private to the app. The password is stored as typed: this is a personal, single-user device.
    private val store = this.context.pcShareStore

    suspend fun load(): PcConnection {
        val stored = read()
        return PcConnection(
            host = stored[KEY_HOST].orEmpty(),
            share = stored[KEY_SHARE].orEmpty(),
            user = stored[KEY_USER].orEmpty(),
            password = stored[KEY_PASSWORD].orEmpty(),
        )
    }

    suspend fun save(connection: PcConnection) {
        try {
            store.edit { preferences ->
                preferences[KEY_HOST] = connection.host
                preferences[KEY_SHARE] = connection.share
                preferences[KEY_USER] = connection.user
                preferences[KEY_PASSWORD] = connection.password
            }
        } catch (_: IOException) {
            // Not saved: the form keeps the values for this session anyway.
        }
    }

    suspend fun treeUri(): Uri? = read()[KEY_TREE]?.let(Uri::parse)

    /** Keeps the access across restarts. Throws SecurityException if Android did not grant it. */
    suspend fun saveTreeUri(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        store.edit { it[KEY_TREE] = uri.toString() }
    }

    private suspend fun read(): Preferences = store.data
        .catch { problem -> if (problem is IOException) emit(emptyPreferences()) else throw problem }
        .first()

    private companion object {
        // Same names as in the old SharedPreferences, so the migration keeps them.
        val KEY_HOST = stringPreferencesKey("host")
        val KEY_SHARE = stringPreferencesKey("share")
        val KEY_USER = stringPreferencesKey("user")
        val KEY_PASSWORD = stringPreferencesKey("password")
        val KEY_TREE = stringPreferencesKey("treeUri")
    }
}
