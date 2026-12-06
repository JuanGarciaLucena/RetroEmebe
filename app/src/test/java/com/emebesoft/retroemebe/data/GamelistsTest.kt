package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.model.Game
import com.emebesoft.retroemebe.model.GameSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.kxml2.io.KXmlParser
import java.io.File

class GamelistsTest {
    @get:Rule val temp = TemporaryFolder()

    // kXML2 instead of Android's parser, which is not available outside the TV.
    private val gamelists = Gamelists(newParser = { KXmlParser() })
    private lateinit var folder: File
    private lateinit var system: GameSystem

    @Before
    fun setUp() {
        folder = temp.newFolder("snes")
        system = GameSystem("snes", "Super Nintendo", folder.path, setOf("sfc", "zip"), "snes9x")
    }

    private fun rom(path: String) = Game(File(folder, path).apply { parentFile?.mkdirs(); writeText("rom") })

    private fun picture(path: String) = File(folder, path).apply { parentFile?.mkdirs(); writeText("png") }

    private fun gamelist(vararg games: String, name: String = "gamelist.xml") {
        File(folder, name).writeText("<?xml version=\"1.0\"?>\n<gameList>\n${games.joinToString("\n")}\n</gameList>\n")
    }

    @Test
    fun `reads title, description, year and cover of a game by its relative path`() {
        val game = rom("Super Mario World (USA).sfc")
        val cover = picture("media/box2dfront/Super Mario World (USA).png")
        gamelist(
            """
            <game>
              <path>./Super Mario World (USA).sfc</path>
              <name>Super Mario World</name>
              <desc>Mario y Yoshi.</desc>
              <releasedate>19901121T000000</releasedate>
              <thumbnail>./media/box2dfront/Super Mario World (USA).png</thumbnail>
            </game>
            """
        )

        val data = gamelists.read(system, listOf(game))[game.file.path]!!

        assertEquals("Super Mario World", data.title)
        assertEquals("Mario y Yoshi.", data.description)
        assertEquals("1990", data.year)
        assertEquals(cover, data.cover)
    }

    @Test
    fun `games in subfolders and paths from another machine are found`() {
        val inFolder = rom("RPG/Chrono Trigger (USA).sfc")
        val absolute = rom("Zelda (USA).sfc")
        gamelist(
            "<game><path>./RPG/Chrono Trigger (USA).sfc</path><name>Chrono Trigger</name></game>",
            "<game><path>/recalbox/share/roms/snes/Zelda (USA).sfc</path><name>Zelda</name></game>",
        )

        val data = gamelists.read(system, listOf(inFolder, absolute))

        assertEquals("Chrono Trigger", data[inFolder.file.path]?.title)
        assertEquals("Zelda", data[absolute.file.path]?.title)
    }

    @Test
    fun `a game moved to another folder is still found by its file name`() {
        val game = rom("Moved/Contra III (USA).sfc")
        gamelist("<game><path>./Contra III (USA).sfc</path><name>Contra III</name></game>")

        assertEquals("Contra III", gamelists.read(system, listOf(game))[game.file.path]?.title)
    }

    @Test
    fun `the cover is the first picture that exists, box art first`() {
        val game = rom("Pilotwings (USA).sfc")
        val screenshot = picture("media/images/Pilotwings (USA).png")
        gamelist(
            """
            <game>
              <path>./Pilotwings (USA).sfc</path>
              <image>./media/images/Pilotwings (USA).png</image>
              <thumbnail>./media/box2dfront/missing.png</thumbnail>
            </game>
            """
        )

        assertEquals(screenshot, gamelists.read(system, listOf(game))[game.file.path]?.cover)
    }

    @Test
    fun `a blank name keeps the title from the file and an odd date gives no year`() {
        val game = rom("F-Zero (USA).sfc")
        gamelist("<game><path>./F-Zero (USA).sfc</path><name> </name><releasedate>unknown</releasedate></game>")

        val data = gamelists.read(system, listOf(game))[game.file.path]!!

        assertEquals("F-Zero", data.title)
        assertEquals("", data.year)
        assertNull(data.cover)
    }

    @Test
    fun `without gamelist, or with a broken one, there is no data`() {
        val game = rom("Mario (USA).sfc")
        assertTrue(gamelists.read(system, listOf(game)).isEmpty())

        File(folder, "gamelist.xml").writeText("<gameList><game><path>./Mario")
        assertTrue(gamelists.read(system, listOf(game)).isEmpty())
    }

    @Test
    fun `the backup gamelist is used when it is the only one`() {
        val game = rom("Mario (USA).sfc")
        gamelist("<game><path>./Mario (USA).sfc</path><name>Mario</name></game>", name = "gamelist.xml.old")

        assertEquals("Mario", gamelists.read(system, listOf(game))[game.file.path]?.title)
    }
}
