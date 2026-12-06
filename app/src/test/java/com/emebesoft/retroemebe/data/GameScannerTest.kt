package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.model.UiTextException
import com.emebesoft.retroemebe.model.GameSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GameScannerTest {
    @get:Rule val temp = TemporaryFolder()

    private fun system(folder: File, extensions: Set<String> = setOf("sfc", "smc", "zip")) =
        GameSystem(id = "snes", name = "Super Nintendo", folder = folder.path, extensions = extensions, core = "snes9x")

    private fun file(root: File, path: String) = File(root, path).apply {
        parentFile?.mkdirs()
        writeText("rom")
    }

    @Test
    fun `finds games in subfolders, by extension in any case, sorted by title`() {
        val root = temp.newFolder("snes")
        file(root, "Zelda (USA).sfc")
        file(root, "RPG/Chrono Trigger (USA).SMC")
        file(root, "Aladdin (Europe).zip")
        file(root, "manual.pdf")

        val titles = scanGames(system(root)).map { it.title }

        assertEquals(listOf("Aladdin", "Chrono Trigger", "Zelda"), titles)
    }

    @Test
    fun `skips hidden files and folders made by the operating system`() {
        val root = temp.newFolder("snes")
        file(root, "Mario (USA).sfc")
        file(root, "._Mario (USA).sfc")
        file(root, "System Volume Information/Old (USA).sfc")
        file(root, "LOST.DIR/Lost (USA).sfc")
        file(root, ".hidden/Secret (USA).sfc")

        assertEquals(listOf("Mario"), scanGames(system(root)).map { it.title })
    }

    @Test(expected = UiTextException::class)
    fun `a missing folder is an error, as when the USB is unplugged`() {
        scanGames(system(File(temp.root, "not-there")))
    }

    @Test
    fun `hasGames looks into subfolders and ignores other files`() {
        val root = temp.newFolder("snes")
        file(root, "notes.txt")
        assertFalse(hasGames(root, setOf("sfc")))

        file(root, "deep/er/Game (USA).SFC")
        assertTrue(hasGames(root, setOf("sfc")))
    }
}
