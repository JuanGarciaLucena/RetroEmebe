package com.emebesoft.retroemebe.data.scraper

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextIOException
import android.content.Context
import android.graphics.BitmapFactory
import android.util.AtomicFile
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.data.CachedPreferences
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal data class GameMetadata(
    val title: String,
    val description: String,
    val cover: File?,
    /** Release year as the database writes it ("1994", "199?"); empty when unknown. */
    val year: String = "",
)

/** A saved record; [source] is the scraper that answered (old records are Libretro's). */
internal data class CachedGame(val metadata: GameMetadata?, val source: String = SOURCE_LIBRETRO)

private val coverKeyPattern = Regex("[a-f0-9]{64}")

// The platform chosen for each system (system id -> platform name). Brings over the old SharedPreferences.
private val Context.scraperPlatformStore: DataStore<Preferences> by preferencesDataStore(
    name = "libretro-scraper",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "libretro-scraper")) },
)

internal class ScraperStore(context: Context) {
    private val directory = File(context.noBackupFilesDir, "libretro")
    private val preferences = CachedPreferences(context.applicationContext.scraperPlatformStore)

    fun platform(system: GameSystem): ScraperPlatform? =
        preferences.current()[stringPreferencesKey(system.id)]?.let(::ScraperPlatform)
            ?: suggestedPlatform(system.id) ?: suggestedPlatform(system.name)

    fun setPlatform(system: GameSystem, platform: ScraperPlatform): Boolean {
        preferences.edit { it[stringPreferencesKey(system.id)] = platform.name }
        return true
    }

    fun useDefaultPlatform(system: GameSystem): Boolean = stringPreferencesKey(system.id) !in preferences.current()

    fun lookup(system: GameSystem, platform: ScraperPlatform, game: Game): CachedGame? {
        val file = recordFile(system, platform, game)
        if (!file.baseFile.exists()) return null
        return try {
            val json = JSONObject(String(file.readFully(), Charsets.UTF_8))
            if (json.getLong("size") != game.file.length() ||
                json.getLong("modified") != game.file.lastModified()
            ) return null
            val title = json.optString("title")
            val source = json.optString("source").ifBlank { SOURCE_LIBRETRO }
            if (title.isBlank()) return CachedGame(null, source)
            val coverKey = json.optString("cover")
            val cover = coverKey.takeIf { it.matches(coverKeyPattern) }
                ?.let { coverFile(it).takeIf(File::isFile) ?: return null }
            CachedGame(GameMetadata(title, json.optString("description"), cover, json.optString("year")), source)
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    /** Saved metadata for the given games, keyed by ROM path. Unreadable records are skipped. */
    fun metadataFor(system: GameSystem, games: List<Game>): Map<String, GameMetadata> {
        val platform = platform(system) ?: return emptyMap()
        return games.mapNotNull { game ->
            runCatching { lookup(system, platform, game) }.getOrNull()
                ?.metadata?.let { game.file.path to it }
        }.toMap()
    }

    fun save(
        system: GameSystem,
        platform: ScraperPlatform,
        game: Game,
        version: RomVersion,
        match: LibretroGame?,
        cover: File?,
        source: String = SOURCE_LIBRETRO,
    ) {
        if (!game.file.isFile || version != game.file.romVersion()) {
            throw UiTextIOException(UiText.res(R.string.scraper_error_rom_changed))
        }
        val json = JSONObject()
            .put("size", version.size)
            .put("modified", version.modified)
            .put("title", match?.title.orEmpty())
            .put("description", match?.description.orEmpty())
            .put("year", match?.year.orEmpty())
            .put("cover", cover?.name.orEmpty())
            .put("source", source)
        writeAtomically(recordFile(system, platform, game), json.toString().toByteArray())
    }

    suspend fun cover(key: String, download: suspend () -> ByteArray?): File? {
        val target = coverFile(sha256(key))
        if (target.isFile) return target
        val bytes = download() ?: return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth < 1 || options.outHeight < 1) {
            throw ScraperException(UiText.res(R.string.scraper_error_bad_cover))
        }
        writeAtomically(AtomicFile(target), bytes)
        return target
    }

    private fun recordFile(system: GameSystem, platform: ScraperPlatform, game: Game): AtomicFile {
        val scope = File(directory, "games/${sha256(system.id)}")
        return AtomicFile(File(scope, "${sha256("${platform.name}:${useDefaultPlatform(system)}:${game.file.absolutePath}")}.json"))
    }

    private fun coverFile(key: String) = File(directory, "covers/$key")

    private fun writeAtomically(file: AtomicFile, bytes: ByteArray) {
        file.baseFile.parentFile?.mkdirs()
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
}
