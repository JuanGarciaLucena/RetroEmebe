package com.emebesoft.retroemebe.data.scraper

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextException
import android.os.SystemClock
import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.data.ScreenScraperCredentials
import com.emebesoft.retroemebe.model.knownSystem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** The account as ScreenScraper reports it, with today's quota. */
internal data class ScreenScraperUser(
    val name: String,
    val level: String,
    val requestsToday: Int,
    val maxRequestsPerDay: Int,
    val maxRequestsPerMinute: Int,
)

/** ScreenScraper refuses to answer for the rest of the day (quota) or at all (credentials, closed API). */
internal class ScreenScraperUnavailable(text: UiText, val untilTomorrow: Boolean) : UiTextException(text)

/**
 * ScreenScraper's API v2: one request at a time, at the pace the account allows.
 * https://www.screenscraper.fr/webapi2.php
 */
internal class ScreenScraperClient(
    private val credentials: ScreenScraperCredentials,
    private val cacheDirectory: File,
) {
    private var systemIds: Map<String, Int>? = null
    private var lastRequest = 0L
    private var minimumGap = 1_200L

    /** Checks the credentials and returns the account. */
    suspend fun user(): ScreenScraperUser {
        val json = request("ssuserInfos.php", emptyMap()) ?: throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_account_unknown), false)
        return parseUser(json.optJSONObject("response")?.optJSONObject("ssuser"))
            ?: throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_account_data), false)
    }

    /** The game, or null when ScreenScraper does not know it. */
    suspend fun findGame(system: GameSystem, game: Game, arcade: Boolean): LibretroGame? {
        val file = game.file
        val parameters = linkedMapOf(
            "romtype" to "rom",
            "romnom" to file.name,
            "romtaille" to file.length().toString(),
        )
        systemId(system)?.let { parameters["systemeid"] = it.toString() }
        // The checksum identifies the exact dump; archives and disc images are found by name and size.
        hashFile(file)?.let { parameters["crc"] = "%08X".format(it.crc) }
        val json = request("jeuInfos.php", parameters) ?: return null
        val response = json.optJSONObject("response") ?: return null
        parseUser(response.optJSONObject("ssuser"))?.let { respectQuota(it) }
        val jeu = response.optJSONObject("jeu") ?: return null
        return parseGame(jeu, arcade)
    }

    /** Downloads a picture from a media URL ScreenScraper returned. */
    suspend fun cover(url: String): ByteArray? {
        // A smaller picture: covers are shown at most about 640 pixels wide.
        val sized = if ("maxwidth=" in url) url else "$url&maxwidth=640"
        return fetch(sized) { readLimited(it, 8 * 1024 * 1024) }
    }

    // ------------------------------------------------------------------ Systems

    /** ScreenScraper's number for a system, matched by the folder names Recalbox and RetroPie use. */
    private suspend fun systemId(system: GameSystem): Int? {
        val ids = systemIds ?: loadSystemIds().also { systemIds = it }
        val names = buildList {
            add(system.id)
            knownSystem(system.id)?.folderNames?.let { addAll(it) }
            add(File(system.folder).name)
        }.map { it.lowercase(Locale.ROOT) }
        return names.firstNotNullOfOrNull { ids[it] } ?: fallbackSystemIds[system.id]
    }

    private suspend fun loadSystemIds(): Map<String, Int> {
        val cache = File(cacheDirectory, "systemes.json")
        val text = cache.takeIf { it.isFile && System.currentTimeMillis() - it.lastModified() < 30L * 24 * 3600 * 1000 }
            ?.readText()
            ?: runCatching { request("systemesListe.php", emptyMap())?.toString() }.getOrNull()
                ?.also { cache.parentFile?.mkdirs(); cache.writeText(it) }
            ?: return emptyMap()
        val systems = runCatching { JSONObject(text).optJSONObject("response")?.optJSONArray("systemes") }.getOrNull()
            ?: return emptyMap()
        val ids = mutableMapOf<String, Int>()
        for (index in 0 until systems.length()) {
            val entry = systems.optJSONObject(index) ?: continue
            val id = entry.optInt("id", -1).takeIf { it > 0 } ?: continue
            val noms = entry.optJSONObject("noms") ?: continue
            // Recalbox names first: RetroEmebe's folders follow the same convention.
            for (key in listOf("nom_recalbox", "nom_retropie", "nom_launchbox")) {
                noms.optString(key).split(',').map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it.isNotEmpty() }
                    .forEach { ids.putIfAbsent(it, id) }
            }
        }
        return ids
    }

    // ------------------------------------------------------------------ Parsing

    private fun parseUser(user: JSONObject?): ScreenScraperUser? {
        user ?: return null
        return ScreenScraperUser(
            name = user.optString("id"),
            level = user.optString("niveau"),
            requestsToday = user.optString("requeststoday").toIntOrNull() ?: 0,
            maxRequestsPerDay = user.optString("maxrequestsperday").toIntOrNull() ?: 0,
            maxRequestsPerMinute = user.optString("maxrequestspermin").toIntOrNull() ?: 0,
        )
    }

    private fun respectQuota(user: ScreenScraperUser) {
        if (user.maxRequestsPerMinute > 0) minimumGap = maxOf(1_000L, 60_000L / user.maxRequestsPerMinute + 100)
        if (user.maxRequestsPerDay > 0 && user.requestsToday >= user.maxRequestsPerDay) {
            throw ScreenScraperUnavailable(
                UiText.res(R.string.screenscraper_error_quota_reached, user.maxRequestsPerDay),
                untilTomorrow = true,
            )
        }
    }

    private fun parseGame(jeu: JSONObject, arcade: Boolean): LibretroGame? {
        val title = byRegion(jeu.optJSONArray("noms"))?.trim().orEmpty()
        if (title.isBlank()) return null
        val synopsis = byLanguage(jeu.optJSONArray("synopsis"))?.trim().orEmpty()
        val year = byRegion(jeu.optJSONArray("dates"))?.take(4)?.takeIf { it.length == 4 }.orEmpty()
        val genre = jeu.optJSONArray("genres")?.let { genres ->
            (0 until genres.length()).mapNotNull { genres.optJSONObject(it) }
                .firstOrNull { it.optString("principale") == "1" }
                ?: genres.optJSONObject(0)
        }?.let { byLanguage(it.optJSONArray("noms")) }
        val publisher = jeu.optJSONObject("editeur")?.optString("text")
        val description = synopsis.ifBlank {
            listOfNotNull(genre, publisher).filter(String::isNotBlank).joinToString(" · ")
        }
        return LibretroGame(
            title = title,
            description = description,
            artwork = cover(jeu.optJSONArray("medias"), arcade),
            year = year,
        )
    }

    /** Box art in the preferred region; arcade games have flyers instead of boxes. */
    private fun cover(medias: JSONArray?, arcade: Boolean): String? {
        medias ?: return null
        val all = (0 until medias.length()).mapNotNull { medias.optJSONObject(it) }
        val types = if (arcade) listOf("flyer", "box-2D", "sstitle", "ss") else listOf("box-2D", "ss", "sstitle")
        for (type in types) {
            val ofType = all.filter { it.optString("type") == type && it.optString("url").isNotBlank() }
            if (ofType.isEmpty()) continue
            val best = ofType.minByOrNull { regionRank(it.optString("region")) } ?: continue
            return best.optString("url")
        }
        return null
    }

    private fun byRegion(values: JSONArray?): String? {
        values ?: return null
        val all = (0 until values.length()).mapNotNull { values.optJSONObject(it) }
            .filter { it.optString("text").isNotBlank() }
        return all.minByOrNull { regionRank(it.optString("region")) }?.optString("text")
    }

    /** Spanish first, then English, then whatever there is. */
    private fun byLanguage(values: JSONArray?): String? {
        values ?: return null
        val all = (0 until values.length()).mapNotNull { values.optJSONObject(it) }
            .filter { it.optString("text").isNotBlank() }
        return all.minByOrNull { languages.indexOf(it.optString("langue")).let { i -> if (i < 0) languages.size else i } }
            ?.optString("text")
    }

    private fun regionRank(region: String): Int = regions.indexOf(region).let { if (it < 0) regions.size else it }

    // ------------------------------------------------------------------ HTTP

    private suspend fun request(endpoint: String, parameters: Map<String, String>): JSONObject? {
        val query = (
            mapOf(
                "devid" to credentials.devId,
                "devpassword" to credentials.devPassword,
                "softname" to SOFTWARE,
                "ssid" to credentials.user,
                "sspassword" to credentials.password,
                "output" to "json",
            ) + parameters
            ).entries.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
        val url = "$API/$endpoint?$query"
        repeat(3) { attempt ->
            pace()
            val result = runCatching { fetch(url) { String(readLimited(it, 4 * 1024 * 1024), Charsets.UTF_8) } }
            val failure = result.exceptionOrNull()
            if (failure is TooManyRequests) {
                // Too fast for the account: wait and try again.
                delay(3_000L * (attempt + 1))
                return@repeat
            }
            if (failure != null) throw failure
            val text = result.getOrNull()?.trim() ?: return null
            // "Not found" sometimes comes back as plain text instead of an HTTP 404.
            if (!text.startsWith("{")) {
                if (text.contains("non trouv", ignoreCase = true) || text.contains("not found", ignoreCase = true)) return null
                throw ScraperException(UiText.res(R.string.screenscraper_error_server, text.take(200)))
            }
            return runCatching { JSONObject(text) }.getOrElse {
                throw ScraperException(UiText.res(R.string.screenscraper_error_unreadable))
            }
        }
        throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_too_fast), false)
    }

    private suspend fun pace() {
        val wait = lastRequest + minimumGap - SystemClock.elapsedRealtime()
        if (wait > 0) delay(wait)
        lastRequest = SystemClock.elapsedRealtime()
    }

    private suspend fun <T> fetch(url: String, read: suspend (InputStream) -> T): T? {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", SOFTWARE)
        }
        try {
            val status = connection.responseCode
            if (status == 200) return connection.inputStream.use { read(it) }
            val body = runCatching { connection.errorStream?.use { String(it.readBytes(), Charsets.UTF_8) } }
                .getOrNull().orEmpty().trim().take(200)
            when (status) {
                // Game not found, or nothing to answer for these parameters.
                400, 404 -> return null
                429 -> throw TooManyRequests()
                401 -> throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_closed_free, body), true)
                403 -> throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_dev_rejected, body), false)
                423 -> throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_api_closed, body), true)
                426 -> throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_blocked, body), false)
                430 -> throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_quota, body), true)
                431 -> throw ScreenScraperUnavailable(UiText.res(R.string.screenscraper_error_too_many_misses, body), true)
                else -> throw ScraperException(UiText.res(R.string.screenscraper_error_http, status, body))
            }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
        val coroutine = currentCoroutineContext()
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        while (true) {
            coroutine.ensureActive()
            val count = input.read(buffer)
            if (count < 0) return output.toByteArray()
            if (output.size() + count > maxBytes) throw ScraperException(UiText.res(R.string.screenscraper_error_too_big))
            output.write(buffer, 0, count)
        }
    }

    private class TooManyRequests : Exception()

    private companion object {
        const val API = "https://www.screenscraper.fr/api2"
        const val SOFTWARE = "RetroEmebe"
        val regions = listOf("eu", "sp", "wor", "us", "ss", "fr", "uk", "jp")
        val languages = listOf("es", "en", "fr")

        /** Used only when ScreenScraper's own list of systems cannot be read. */
        val fallbackSystemIds = mapOf(
            "megadrive" to 1, "mastersystem" to 2, "nes" to 3, "snes" to 4, "gb" to 9, "gbc" to 10,
            "gba" to 12, "n64" to 14, "nds" to 15, "sega32x" to 19, "segacd" to 20, "gamegear" to 21,
            "saturn" to 22, "dreamcast" to 23, "ngp" to 25, "atari2600" to 26, "lynx" to 28,
            "pcengine" to 31, "atari7800" to 41, "wonderswan" to 45, "wonderswancolor" to 46,
            "psx" to 57, "psp" to 61, "mame" to 75, "fbneo" to 75, "ngpc" to 82, "fds" to 106,
            "msx" to 113, "pcenginecd" to 114, "neogeo" to 142,
        )
    }
}
