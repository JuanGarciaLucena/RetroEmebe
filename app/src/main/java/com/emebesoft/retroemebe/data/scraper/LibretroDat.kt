package com.emebesoft.retroemebe.data.scraper

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedReader

internal data class DatGame(val title: String, val description: String, val year: String)
internal data class RomHash(val crc: Long, val size: Long)

internal class LibretroDat(private val arcade: Boolean) {
    private val names = mutableMapOf<String, DatGame>()
    private val hashes = mutableMapOf<RomHash, DatGame>()

    val hasHashes: Boolean get() = hashes.isNotEmpty()

    fun byFilename(name: String): DatGame? = names[normalizedName(name)]
    fun byHash(hash: RomHash?): DatGame? = hash?.let(hashes::get)

    suspend fun read(reader: BufferedReader) {
        val coroutine = currentCoroutineContext()
        var depth = 0
        var block = ""
        var key: String? = null
        var inRom = false
        val fields = mutableMapOf<String, String>()
        val rom = mutableMapOf<String, String>()
        val roms = mutableListOf<Map<String, String>>()

        reader.lineSequence().forEach { line ->
            coroutine.ensureActive()
            for (match in tokens.findAll(line.removePrefix("\uFEFF").substringBefore('\u0000'))) {
                val token = match.value
                when (token) {
                    "(" -> {
                        if (depth == 0) block = key.orEmpty()
                        if (depth == 1 && key == "rom") {
                            inRom = true
                            rom.clear()
                        }
                        depth++
                        key = null
                    }
                    ")" -> {
                        if (depth == 2 && inRom) {
                            roms.add(rom.toMap())
                            inRom = false
                        }
                        if (depth == 1) {
                            if (block == "game" || block == "machine") addGame(fields, roms)
                            fields.clear()
                            roms.clear()
                        }
                        if (depth > 0) depth--
                        key = null
                    }
                    else -> {
                        val field = key
                        if (field == null) {
                            key = token
                        } else {
                            val value = if (token.startsWith('"')) {
                                token.substring(1, token.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
                            } else token
                            if (depth == 1) fields[field] = value
                            if (depth == 2 && inRom) rom[field] = value
                            key = null
                        }
                    }
                }
            }
        }
    }

    private fun addGame(fields: Map<String, String>, roms: List<Map<String, String>>) {
        val name = fields["name"] ?: return
        val description = fields["description"]?.takeIf { it.isNotBlank() && it != name }
        val title = if (arcade) description ?: name else name
        // The year goes apart; the description is the synopsis, or genre and publisher when there is none.
        val year = (fields["releaseyear"] ?: fields["year"])?.trim().orEmpty()
        val summary = fields["synopsis"]?.takeIf(String::isNotBlank)
            ?: listOfNotNull(fields["genre"], fields["publisher"] ?: fields["manufacturer"])
                .filter(String::isNotBlank).joinToString(" · ")
        val game = DatGame(title, summary, year)
        names.putIfAbsent(normalizedName(name), game)
        for (rom in roms) {
            rom["name"]?.substringBeforeLast('.')?.let {
                names.putIfAbsent(normalizedName(it), game)
            }
            val crc = rom["crc"]?.toLongOrNull(16) ?: continue
            val size = rom["size"]?.toLongOrNull() ?: continue
            hashes.putIfAbsent(RomHash(crc, size), game)
        }
    }

    private companion object {
        val tokens = Regex("\"(?:[^\"\\\\]|\\\\.)*\"|[()]|[^\\s()\"]+")
    }
}
