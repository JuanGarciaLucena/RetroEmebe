package com.emebesoft.retroemebe.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KnownSystemsTest {

    @Test
    fun `folder names are compared without case, spaces, symbols or accents`() {
        assertEquals("megadrive", folderKey("Mega Drive"))
        assertEquals("megadrive", folderKey("mega-drive"))
        assertEquals(folderKey("PlayStation"), folderKey("playstation"))
        assertEquals("pcengine", folderKey("PC Éngine"))
    }

    @Test
    fun `extensions are read with any separator, without dots and in lower case`() {
        assertEquals(setOf("zip", "7z", "bin", "md"), parseExtensions(".ZIP, 7z;bin  .md"))
        assertEquals(emptySet<String>(), parseExtensions(" , ; "))
    }

    @Test
    fun `game titles drop region and dump tags but keep the rest`() {
        assertEquals("Sonic The Hedgehog", Game(File("Sonic The Hedgehog (Europe).zip")).title)
        assertEquals("Super Mario World", Game(File("Super_Mario_World_(USA)_[!].sfc")).title)
        assertEquals("Street Fighter II' Turbo", Game(File("Street Fighter II' Turbo (Japan) (Rev 1).sfc")).title)
    }

    @Test
    fun `a title that is only a tag is kept as it is`() {
        assertEquals("(Europe)", Game(File("(Europe).zip")).title)
    }

    @Test
    fun `known systems have a unique key, a core and extensions`() {
        val keys = knownSystems.map { it.key }
        assertEquals("repeated system keys", keys.size, keys.toSet().size)
        for (system in knownSystems) {
            assertTrue("${system.key} has no core", system.core.isNotBlank())
            assertTrue("${system.key} has no extensions", system.extensions.isNotEmpty())
        }
    }

    @Test
    fun `no folder name belongs to two systems`() {
        val owners = knownSystems.flatMap { system -> system.folderNames.map { it to system.key } }
            .groupBy({ it.first }, { it.second })
            .filterValues { it.size > 1 }
        assertTrue("folder names claimed by more than one system: $owners", owners.isEmpty())
    }

    @Test
    fun `common folder names are recognised`() {
        fun systemFor(folder: String) = knownSystems.firstOrNull { folderKey(folder) in it.folderNames }?.key
        assertEquals("megadrive", systemFor("Genesis"))
        assertEquals("snes", systemFor("Super Nintendo"))
        assertEquals("psx", systemFor("PS1"))
        assertEquals("pcengine", systemFor("TurboGrafx-16"))
        assertNull(systemFor("Mis fotos"))
        assertNotNull(knownSystem("gba"))
    }
}
