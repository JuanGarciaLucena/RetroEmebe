package com.emebesoft.retroemebe.data

import android.util.Xml
import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem
import com.emebesoft.retroemebe.data.scraper.GameMetadata
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.Locale

/**
 * Game data the user already has: the gamelist.xml that EmulationStation-style frontends and
 * scrapers (Skyscraper, ES-DE, Batocera, Recalbox, ARRM…) leave in each system's folder, with
 * the pictures it points to. RetroEmebe only reads those files; nothing is downloaded.
 *
 *     <gameList>
 *       <game>
 *         <path>./Sonic The Hedgehog (Europe).zip</path>
 *         <name>Sonic the Hedgehog</name>
 *         <desc>…</desc>
 *         <releasedate>19910623T000000</releasedate>
 *         <thumbnail>./media/box2dfront/Sonic The Hedgehog (Europe).png</thumbnail>
 *         <image>./media/images/Sonic The Hedgehog (Europe).png</image>
 *       </game>
 *     </gameList>
 */
internal class Gamelists(
    /** Android's XML parser; tests pass one that runs without Android. */
    private val newParser: () -> XmlPullParser = Xml::newPullParser,
) {

    /** Data by ROM path for the [games] of [system]; empty when its folder has no gamelist.xml. */
    fun read(system: GameSystem, games: List<Game>): Map<String, GameMetadata> {
        val folder = File(system.folder)
        val gamelist = gamelistFile(folder) ?: return emptyMap()
        val entries = runCatching { parse(gamelist) }.getOrDefault(emptyList())
        if (entries.isEmpty()) return emptyMap()

        // An entry is found by its path relative to the folder, or by file name when the
        // gamelist was written on another machine with absolute paths.
        val byRelative = entries.associateBy { relativeKey(it.path, folder) }
        val byName = entries.groupBy { File(it.path).name.lowercase(Locale.ROOT) }
            .filterValues { it.size == 1 }.mapValues { it.value.first() }

        val result = mutableMapOf<String, GameMetadata>()
        for (game in games) {
            val relative = game.file.relativeToOrNull(folder)?.invariantSeparatorsPath?.lowercase(Locale.ROOT)
            val entry = relative?.let { byRelative[it] } ?: byName[game.file.name.lowercase(Locale.ROOT)] ?: continue
            val title = entry.name.trim().ifBlank { game.title }
            val cover = entry.images.firstNotNullOfOrNull { resolve(it, gamelist.parentFile ?: folder, folder) }
            result[game.file.path] = GameMetadata(
                title = title,
                description = entry.description.trim(),
                cover = cover,
                year = entry.releaseDate.take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }.orEmpty(),
            )
        }
        return result
    }

    private fun gamelistFile(folder: File): File? =
        listOf(File(folder, "gamelist.xml"), File(folder, "gamelist.xml.old"))
            .firstOrNull { it.isFile && it.canRead() }

    private data class Entry(
        val path: String,
        val name: String,
        val description: String,
        val releaseDate: String,
        /** Pictures in order of preference: box art first. */
        val images: List<String>,
    )

    private fun parse(file: File): List<Entry> = file.inputStream().buffered().use { input ->
        val parser = newParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(input, null)
        }
        val entries = mutableListOf<Entry>()
        var fields: MutableMap<String, String>? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when {
                    parser.name == "game" -> fields = mutableMapOf()
                    fields != null && parser.depth == 3 -> {
                        val tag = parser.name
                        fields[tag] = runCatching { parser.nextText() }.getOrDefault("")
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "game") {
                    fields?.let { values ->
                        val path = values["path"].orEmpty()
                        if (path.isNotBlank()) {
                            entries += Entry(
                                path = path,
                                name = values["name"].orEmpty(),
                                description = values["desc"].orEmpty(),
                                releaseDate = values["releasedate"].orEmpty(),
                                images = listOf("thumbnail", "boxart", "cover", "image", "marquee")
                                    .mapNotNull { values[it]?.takeIf(String::isNotBlank) },
                            )
                        }
                    }
                    fields = null
                }
            }
            event = parser.next()
        }
        entries
    }

    /** "./sub/Game.zip" or "/recalbox/share/roms/snes/sub/Game.zip" → "sub/game.zip". */
    private fun relativeKey(path: String, folder: File): String {
        val clean = path.replace('\\', '/')
        val relative = when {
            clean.startsWith("./") -> clean.removePrefix("./")
            clean.startsWith("/") -> {
                // Absolute path from another machine: keep what comes after the system's folder name.
                val marker = "/${folder.name}/"
                clean.substringAfter(marker, File(clean).name)
            }
            else -> clean
        }
        return relative.lowercase(Locale.ROOT)
    }

    /** A picture path of the gamelist as a readable file on this device, or null. */
    private fun resolve(path: String, gamelistFolder: File, systemFolder: File): File? {
        val clean = path.replace('\\', '/')
        val candidates = buildList {
            if (clean.startsWith("/")) {
                add(File(clean))
                // Written on another machine: the same path inside this system's folder.
                clean.substringAfter("/${systemFolder.name}/", "").takeIf { it.isNotEmpty() }
                    ?.let { add(File(systemFolder, it)) }
            } else {
                add(File(gamelistFolder, clean.removePrefix("./")))
            }
        }
        return candidates.firstOrNull { it.isFile && it.canRead() }
    }
}
