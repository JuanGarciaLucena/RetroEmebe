package com.emebesoft.retroemebe.data

import android.content.Context
import android.graphics.BitmapFactory
import com.emebesoft.retroemebe.model.KnownSystem
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Summary and photo of a system from Spanish Wikipedia (CC BY-SA). */
internal data class SystemInfo(
    val title: String,
    val description: String,
    val extract: String,
    val image: File?,
)

/** Downloads each system's information once and keeps it on disk, so it also works offline. */
internal class SystemInfoRepository(context: Context) {
    private val directory = File(context.noBackupFilesDir, "wikipedia")

    fun cached(key: String): SystemInfo? {
        val file = File(directory, "$key.json")
        if (!file.isFile) return null
        return runCatching {
            val json = JSONObject(file.readText())
            val image = json.optString("image").takeIf { it.isNotBlank() }
                ?.let { File(directory, it) }?.takeIf(File::isFile)
            SystemInfo(json.getString("title"), json.optString("description"), json.optString("extract"), image)
        }.getOrNull()
    }

    /**
     * Blocking network call: run it off the main thread. Tries the article in the table and,
     * if it does not exist or is a disambiguation page, searches by name and manufacturer.
     * Returns null when Wikipedia has nothing usable.
     */
    fun fetch(system: KnownSystem): SystemInfo? {
        val summary = summary(system.wikipediaTitle)
            ?: search("${system.name} ${system.manufacturer}")?.let(::summary)
            ?: return null
        val title = summary.optString("title")
        val description = summary.optString("description")
        val extract = summary.optString("extract")
        if (title.isBlank() || extract.isBlank()) return null

        directory.mkdirs()
        val imageName = "${system.key}.img"
        val image = summary.optJSONObject("thumbnail")?.optString("source")
            ?.takeIf { it.startsWith("https://") }
            ?.let { downloadImage(it, File(directory, imageName)) }
        val json = JSONObject()
            .put("title", title)
            .put("description", description)
            .put("extract", extract)
            .put("image", if (image != null) imageName else "")
        File(directory, "${system.key}.json").writeText(json.toString())
        return SystemInfo(title, description, extract, image)
    }

    private fun summary(title: String): JSONObject? {
        val path = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        val json = getJson("$BASE/api/rest_v1/page/summary/$path") ?: return null
        return json.takeIf { it.optString("type") != "disambiguation" }
    }

    private fun search(query: String): String? {
        val terms = URLEncoder.encode(query, "UTF-8")
        val json = getJson("$BASE/w/api.php?action=query&list=search&srlimit=1&format=json&srsearch=$terms")
            ?: return null
        return json.optJSONObject("query")?.optJSONArray("search")?.optJSONObject(0)
            ?.optString("title")?.takeIf { it.isNotBlank() }
    }

    private fun downloadImage(url: String, target: File): File? {
        // Summaries link a 320 px thumbnail; Wikimedia serves a wider one by changing the width in the path.
        val wider = url.replace(Regex("""/\d+px-"""), "/640px-")
        val bytes = (if (wider != url) get(wider, MAX_IMAGE_BYTES) else null)
            ?: get(url, MAX_IMAGE_BYTES)
            ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth < 1 || bounds.outHeight < 1) return null
        target.writeBytes(bytes)
        return target
    }

    private fun getJson(url: String): JSONObject? =
        get(url, MAX_JSON_BYTES)?.let { runCatching { JSONObject(String(it, Charsets.UTF_8)) }.getOrNull() }

    /** Returns null for any answer other than 200, or a body larger than [maxBytes]. */
    private fun get(url: String, maxBytes: Int): ByteArray? {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        // Wikimedia asks every client to identify itself.
        connection.setRequestProperty("User-Agent", USER_AGENT)
        try {
            if (connection.responseCode != 200) return null
            return connection.inputStream.use { input -> readLimited(input, maxBytes) }
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream, maxBytes: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var count = input.read(buffer)
        while (count >= 0) {
            if (output.size() + count > maxBytes) return null
            output.write(buffer, 0, count)
            count = input.read(buffer)
        }
        return output.toByteArray()
    }

    private companion object {
        const val BASE = "https://es.wikipedia.org"
        const val USER_AGENT = "RetroEmebe/1.0 (frontend personal de emuladores para Android TV)"
        const val MAX_JSON_BYTES = 512 * 1024
        const val MAX_IMAGE_BYTES = 4 * 1024 * 1024
    }
}
