package com.emebesoft.retroemebe.data.scraper

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextException
import com.emebesoft.retroemebe.model.UiTextIOException
import com.emebesoft.retroemebe.model.Game
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipInputStream

/** A scraper failure for this game or request; its text is meant for the user. */
internal class ScraperException(text: UiText) : UiTextException(text)

internal data class LibretroGame(
    val title: String,
    val description: String,
    val artwork: String?,
    val year: String = "",
)
internal data class RomVersion(val size: Long, val modified: Long)

internal fun File.romVersion() = RomVersion(length(), lastModified())

internal class LibretroScraper {
    private val catalogs = mutableMapOf<ScraperPlatform, LibretroDat>()
    private val covers = mutableMapOf<ScraperPlatform, Map<String, List<String>>>()

    suspend fun platforms(): List<ScraperPlatform> {
        val names = directoryEntries("$thumbnails/", directories = true)
        return names.filterNot { it == "stats" }.sortedBy { it.lowercase(Locale.ROOT) }.map(::ScraperPlatform)
    }

    suspend fun findGame(platform: ScraperPlatform, game: Game, mixed: Boolean): LibretroGame? {
        val file = game.file
        val entry = if (!platform.isArcade && file.extension.equals("zip", true)) zipRom(file) else null
        val extension = entry?.name?.substringAfterLast('.', "") ?: file.extension
        val source = platform.forFile(extension, mixed)
        val match = findInPlatform(source, game, entry)
        if (match != null || !mixed || entry != null || file.extension.lowercase(Locale.ROOT) !in compressedExtensions) {
            return match
        }
        val alternate = when (platform.name) {
            "Nintendo - Game Boy" -> platform.forFile("gbc", true)
            "Nintendo - Nintendo Entertainment System" -> platform.forFile("fds", true)
            "NEC - PC Engine - TurboGrafx 16" -> platform.forFile("cue", true)
            else -> return null
        }
        return findInPlatform(alternate, game, null)
    }

    private suspend fun findInPlatform(
        platform: ScraperPlatform,
        game: Game,
        entry: ZipRom?,
    ): LibretroGame? {
        val catalog = catalogs[platform] ?: loadCatalog(platform).also { catalogs[platform] = it }
        val fileName = game.file.nameWithoutExtension
        val entryName = entry?.name?.substringBeforeLast('.')
        val hash = if (catalog.hasHashes) entry?.hash ?: hashFile(game.file) else null
        val match = catalog.byHash(hash)
            ?: entryName?.let(catalog::byFilename)
            ?: catalog.byFilename(fileName)
        val art = covers[platform] ?: loadCovers(platform).also { covers[platform] = it }
        val artwork = listOfNotNull(match?.title, entryName, fileName)
            .firstNotNullOfOrNull { name -> exactArtwork(art, name) }
            ?: listOfNotNull(match?.title, entryName, fileName)
                .firstNotNullOfOrNull { name -> regionalArtwork(art, name) }
        if (match == null && artwork == null) return null
        val title = match?.title ?: artwork?.substringBeforeLast('.') ?: fileName
        return LibretroGame(
            title = (if (platform.isArcade) title else shortTitle(title))
                .replace('_', ' ').ifBlank { game.title },
            description = match?.description.orEmpty(),
            year = match?.year.orEmpty(),
            artwork = artwork?.let { "${coverDirectory(platform)}/${encodePath(it)}" },
        )
    }

    suspend fun cover(url: String): ByteArray? =
        fetch(url) { readLimited(it, maxBytes = 8 * 1024 * 1024) }

    private suspend fun loadCatalog(platform: ScraperPlatform): LibretroDat {
        val catalog = LibretroDat(platform.isArcade)
        val base = "https://raw.githubusercontent.com/libretro/libretro-database/master"
        val name = encodePath(platform.name)
        val directories = when {
            platform.name == "FBNeo - Arcade Games" -> listOf("metadat/fbneo-split")
            platform.name == "MAME" -> listOf("metadat/mame")
            platform.name in discSystems -> listOf("metadat/redump", "dat")
            else -> listOf("metadat/no-intro", "dat", "metadat/tosec")
        }
        for (directory in directories) {
            // Parse while downloading: buffering a whole DAT in memory can exhaust the heap on a TV.
            val found = fetch("$base/$directory/$name.dat") { input ->
                LimitedInputStream(input, 24L * 1024 * 1024).bufferedReader().use { catalog.read(it) }
            }
            if (found != null) break
        }
        return catalog
    }

    private suspend fun loadCovers(platform: ScraperPlatform): Map<String, List<String>> {
        val entries = directoryEntries("${coverDirectory(platform)}/", directories = false)
        return entries.groupBy { artworkTitleKey(it.substringBeforeLast('.')) }
    }

    private fun coverDirectory(platform: ScraperPlatform) =
        "$thumbnails/${encodePath(platform.name)}/Named_Boxarts"

    private suspend fun directoryEntries(url: String, directories: Boolean): List<String> {
        val coroutine = currentCoroutineContext()
        // Read the index line by line instead of holding the whole HTML page as a String.
        return fetch(url) { input ->
            var isIndex = false
            val names = linkedSetOf<String>()
            LimitedInputStream(input, 12L * 1024 * 1024).bufferedReader().use { reader ->
                reader.lineSequence().forEach { line ->
                    coroutine.ensureActive()
                    if (!isIndex && line.contains("Index of", ignoreCase = true)) isIndex = true
                    for (link in hrefs.findAll(line)) {
                        entryName(link.groupValues[1], directories)?.let(names::add)
                    }
                }
            }
            if (!isIndex) throw ScraperException(UiText.res(R.string.scraper_error_libretro_index))
            names.toList()
        } ?: emptyList()
    }

    private fun entryName(path: String, directories: Boolean): String? {
        val matchesType = if (directories) path.endsWith('/') else path.endsWith(".png", true)
        if (!matchesType) return null
        return try {
            URLDecoder.decode(path.removeSuffix("/").replace("+", "%2B"), "UTF-8")
                .takeIf { it.isNotBlank() && it !in setOf(".", "..") && '/' !in it && '\\' !in it }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private suspend fun <T> fetch(url: String, read: suspend (InputStream) -> T): T? {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.apply {
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "RetroEmebe")
        }
        try {
            return when (val status = connection.responseCode) {
                200 -> connection.inputStream.use { read(it) }
                404 -> null
                else -> throw ScraperException(UiText.Raw("HTTP $status ${connection.responseMessage.orEmpty()} ($url)"))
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
            if (output.size() + count > maxBytes) throw ScraperException(UiText.res(R.string.scraper_error_libretro_too_big))
            output.write(buffer, 0, count)
        }
    }

    private companion object {
        const val thumbnails = "https://thumbnails.libretro.com"
        val hrefs = Regex("""href="([^"?#]+)"""", RegexOption.IGNORE_CASE)
        val discSystems = setOf(
            "Sony - PlayStation", "Sony - PlayStation 2", "Sony - PlayStation Portable",
            "Sega - Mega-CD - Sega CD", "Sega - Saturn", "Sega - Dreamcast",
            "Nintendo - GameCube", "Nintendo - Wii", "NEC - PC Engine CD - TurboGrafx-CD",
        )
    }
}

private class LimitedInputStream(input: InputStream, private val maxBytes: Long) : FilterInputStream(input) {
    private var total = 0L

    override fun read(): Int = super.read().also { if (it >= 0) count(1) }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        super.read(buffer, offset, length).also { if (it > 0) count(it.toLong()) }

    override fun skip(n: Long): Long = super.skip(n).also { count(it) }

    private fun count(bytes: Long) {
        total += bytes
        if (total > maxBytes) throw ScraperException(UiText.res(R.string.scraper_error_libretro_too_big))
    }
}

private fun encodePath(part: String) = URLEncoder.encode(part, "UTF-8").replace("+", "%20")

private val tags = Regex("""\s*\([^()]*\)|\s*\[[^\[\]]*\]""")
private val regions = Regex("""\b(USA|Europe|World|Japan|Spain|Brazil|Korea|France|Germany|Australia|Asia|Canada|Italy|UK)\b""", RegexOption.IGNORE_CASE)
private val prerelease = Regex("""\((Beta|Proto|Demo|Sample|Pirate|Hack|Unl)(?:[ )])""", RegexOption.IGNORE_CASE)

private fun shortTitle(label: String) = label.replace(tags, "").trim()

private val trailingArticle = Regex("""^(.+), (The|An|A)$""", RegexOption.IGNORE_CASE)

private fun artworkTitleKey(label: String): String {
    val title = shortTitle(label)
    return normalizedName(trailingArticle.replace(title, "$2 $1"))
}

private fun exactArtwork(index: Map<String, List<String>>, name: String): String? =
    index[artworkTitleKey(name)].orEmpty().firstOrNull {
        normalizedName(it.substringBeforeLast('.')) == normalizedName(name)
    }

private fun regionalArtwork(index: Map<String, List<String>>, name: String): String? {
    val candidates = index[artworkTitleKey(name)].orEmpty()
    val desired = tags.findAll(name).flatMap { regions.findAll(it.value) }
        .map { it.value.lowercase(Locale.ROOT) }.toSet()
    return candidates.minWithOrNull(compareBy<String>(
        { if (prerelease.containsMatchIn(it)) 1 else 0 },
        {
            val actual = tags.findAll(it).flatMap { tag -> regions.findAll(tag.value) }
                .map { match -> match.value.lowercase(Locale.ROOT) }.toSet()
            when {
                desired.any { region -> region in actual } -> 0
                "world" in actual -> 1
                "europe" in actual -> 2
                "usa" in actual -> 3
                else -> 4
            }
        },
        { it.length },
        { it },
    ))
}

private data class ZipRom(val name: String, val hash: RomHash)

private val zipMetadataExtensions = setOf("txt", "nfo", "diz", "pdf", "png", "jpg")
private const val hashReadLimit = 64L * 1024 * 1024

private suspend fun zipRom(file: File): ZipRom? {
    val coroutine = currentCoroutineContext()
    val buffer = ByteArray(128 * 1024)
    var remaining = hashReadLimit
    var rom: ZipRom? = null
    // Use stream reads so a storage failure can be reported as an IOException.
    ZipInputStream(file.inputStream().buffered()).use { archive ->
        while (true) {
            coroutine.ensureActive()
            val entry = archive.nextEntry ?: break
            val name = entry.name.substringAfterLast('/')
            val isRom = !entry.isDirectory && !name.startsWith('.') &&
                !entry.name.startsWith("__MACOSX/") &&
                name.substringAfterLast('.', "").lowercase(Locale.ROOT) !in zipMetadataExtensions
            if (isRom && rom != null) return null
            if (entry.size > remaining) return null

            // Read to the end so the stream validates the CRC and resolves data descriptors.
            while (true) {
                coroutine.ensureActive()
                val count = archive.read(buffer)
                if (count < 0) break
                remaining -= count
                if (remaining < 0) return null
            }
            if (isRom && entry.crc >= 0 && entry.size >= 0) {
                rom = ZipRom(name, RomHash(entry.crc, entry.size))
            }
        }
    }
    return rom
}

private val compressedExtensions = setOf("zip", "7z")
private val unhashableExtensions = compressedExtensions + setOf("chd", "cue", "m3u", "pbp")

internal suspend fun hashFile(file: File): RomHash? {
    val extension = file.extension.lowercase(Locale.ROOT)
    val size = file.length()
    if (extension in unhashableExtensions || size > hashReadLimit) {
        return null
    }
    val coroutine = currentCoroutineContext()
    val crc = CRC32()
    val buffer = ByteArray(128 * 1024)
    var bytesRead = 0L
    file.inputStream().use {
        while (true) {
            coroutine.ensureActive()
            val count = it.read(buffer)
            if (count < 0) break
            crc.update(buffer, 0, count)
            bytesRead += count
        }
    }
    if (bytesRead != size) throw UiTextIOException(UiText.res(R.string.scraper_error_incomplete_read, bytesRead, size))
    return RomHash(crc.value, size)
}
