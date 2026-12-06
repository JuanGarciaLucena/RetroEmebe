package com.emebesoft.retroemebe.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.emebesoft.retroemebe.BuildConfig
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException

/** What ScreenScraper's API asks for: the developer's credentials and the user's account. */
internal data class ScreenScraperCredentials(
    val devId: String,
    val devPassword: String,
    val user: String,
    val password: String,
) {
    val complete: Boolean
        get() = devId.isNotBlank() && devPassword.isNotBlank() && user.isNotBlank() && password.isNotBlank()
}

// One DataStore per file and process: declared once, at the top level. The first time, it brings
// over what was saved in the old SharedPreferences of the same name (and then deletes them).
private val Context.screenScraperStore: DataStore<Preferences> by preferencesDataStore(
    name = "screenscraper",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "screenscraper")) },
)

/**
 * Kept only on the TV, like the PC connection. What the user typed wins; otherwise the values
 * built into this version are used: the personal version brings its owner's account (from
 * local.properties), the Google Play version brings none, at most the developer credentials.
 */
internal class ScreenScraperSettings(context: Context) {
    private val store = context.applicationContext.screenScraperStore

    /** This version carries the developer credentials, so users only enter their own account. */
    val developerBuiltIn: Boolean
        get() = BuildConfig.SS_DEV_ID.isNotBlank() && BuildConfig.SS_DEV_PASSWORD.isNotBlank()

    suspend fun load(): ScreenScraperCredentials {
        val stored = read()
        return ScreenScraperCredentials(
            devId = if (developerBuiltIn) BuildConfig.SS_DEV_ID else stored[KEY_DEV_ID].orEmpty(),
            devPassword = if (developerBuiltIn) BuildConfig.SS_DEV_PASSWORD else stored[KEY_DEV_PASSWORD].orEmpty(),
            user = stored[KEY_USER].orEmpty().ifBlank { BuildConfig.SS_USER },
            password = stored[KEY_PASSWORD].orEmpty().ifBlank { BuildConfig.SS_PASSWORD },
        )
    }

    /** Forgets everything typed on this TV (built-in values, if any, apply again). */
    suspend fun clear(): Boolean = try {
        store.edit { it.clear() }
        true
    } catch (_: IOException) {
        false
    }

    /** The credentials when every field is filled in, otherwise null (the scraper uses Libretro). */
    suspend fun credentials(): ScreenScraperCredentials? =
        if (!BuildConfig.SCREENSCRAPER) null else load().takeIf { it.complete }

    // Only disk errors count as failures: a cancelled screen must stay cancelled.
    suspend fun save(credentials: ScreenScraperCredentials): Boolean = try {
        store.edit { preferences ->
            preferences[KEY_USER] = credentials.user.trim()
            preferences[KEY_PASSWORD] = credentials.password
            // Built-in developer credentials are never copied to the TV's settings.
            if (!developerBuiltIn) {
                preferences[KEY_DEV_ID] = credentials.devId.trim()
                preferences[KEY_DEV_PASSWORD] = credentials.devPassword
            }
        }
        true
    } catch (_: IOException) {
        false
    }

    /** A file that cannot be read counts as empty, as an unreadable SharedPreferences did. */
    private suspend fun read(): Preferences = store.data
        .catch { problem -> if (problem is IOException) emit(emptyPreferences()) else throw problem }
        .first()

    private companion object {
        // Same names as in the old SharedPreferences, so the migration keeps them.
        val KEY_DEV_ID = stringPreferencesKey("devId")
        val KEY_DEV_PASSWORD = stringPreferencesKey("devPassword")
        val KEY_USER = stringPreferencesKey("user")
        val KEY_PASSWORD = stringPreferencesKey("password")
    }
}
