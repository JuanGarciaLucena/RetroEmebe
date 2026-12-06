package com.emebesoft.retroemebe.data.retroarch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RetroArchConfigTextTest {

    @Test
    fun `bindings are kept and read back unchanged`() {
        val bindings = mapOf("input_player1_a_btn" to "97", "input_player1_l2_axis" to "+6")
        assertEquals(bindings, decodeBindings(encodeBindings(bindings)))
        assertEquals(emptyMap<String, String>(), decodeBindings(null))
        assertEquals(mapOf("a" to "1"), decodeBindings("a=1\nbroken\n=2\nb="))
    }

    @Test
    fun `remaps are kept and read back, ignoring unknown buttons and buttons sent to themselves`() {
        val remap = mapOf(RetroPadButton.A to RetroPadButton.B, RetroPadButton.L2 to RetroPadButton.R2)
        assertEquals(remap, decodeRemap(encodeRemap(remap)))
        assertEquals(mapOf(RetroPadButton.X to RetroPadButton.Y), decodeRemap("X:Y,A:A,FOO:B,"))
        assertEquals(emptyMap<RetroPadButton, RetroPadButton>(), decodeRemap(""))
    }

    @Test
    fun `without hotkey, exit, save and load are not written`() {
        val values = retroArchConfigValues(emptyMap(), ControlsConfig(exit = 100, save = 102, load = 103), null)
        assertFalse("input_exit_emulator_btn" in values)
        assertFalse("input_save_state_btn" in values)
        assertFalse("input_load_state_btn" in values)
        assertFalse("quit_press_twice" in values)
    }

    @Test
    fun `with hotkey, the shortcuts are written and exit needs only one press`() {
        val config = ControlsConfig(hotkey = 109, exit = 108, save = 102, load = 103)
        val values = retroArchConfigValues(emptyMap(), config, null)
        assertEquals("109", values["input_enable_hotkey_btn"])
        assertEquals("108", values["input_exit_emulator_btn"])
        assertEquals("102", values["input_save_state_btn"])
        assertEquals("103", values["input_load_state_btn"])
        assertEquals("false", values["quit_press_twice"])
    }

    @Test
    fun `a button RetroEmebe set before and is now unset goes back to nul`() {
        val previous = ControlsConfig(hotkey = 109, save = 102)
        val values = retroArchConfigValues(emptyMap(), ControlsConfig(hotkey = 109), previous)
        assertEquals("nul", values["input_save_state_btn"])
        assertFalse("input_load_state_btn" in values)
    }

    @Test
    fun `the coin button wins over the select of the controller set-up`() {
        val bindings = mapOf("input_player1_select_btn" to "4", "input_player1_a_btn" to "97")
        val values = retroArchConfigValues(bindings, ControlsConfig(coin = 110), null)
        assertEquals("110", values["input_player1_select_btn"])
        assertEquals("97", values["input_player1_a_btn"])
    }

    @Test
    fun `the menu combo is written only when it is not RetroArch's own`() {
        assertFalse("input_menu_toggle_gamepad_combo" in retroArchConfigValues(emptyMap(), ControlsConfig(), null))
        val values = retroArchConfigValues(emptyMap(), ControlsConfig(menuCombo = MenuCombo.L3_R3), null)
        assertEquals("2", values["input_menu_toggle_gamepad_combo"])
    }

    @Test
    fun `patching replaces lines in place, keeps the rest and adds the missing ones at the end`() {
        val lines = listOf(
            "# comment",
            "input_enable_hotkey_btn = \"nul\"",
            "video_smooth=\"false\"",
            "input_save_state_btn= \"4\"",
        )
        val patched = patchedConfigLines(lines, mapOf("input_enable_hotkey_btn" to "109", "input_save_state_btn" to "102", "auto_remaps_enable" to "true"))
        assertEquals(
            listOf(
                "# comment",
                "input_enable_hotkey_btn = \"109\"",
                "video_smooth=\"false\"",
                "input_save_state_btn = \"102\"",
                "auto_remaps_enable = \"true\"",
            ),
            patched,
        )
    }

    @Test
    fun `the remap file repeats the remap for four players with RetroArch's button numbers`() {
        val text = remapFileText(mapOf(RetroPadButton.A to RetroPadButton.B))
        assertEquals((1..4).joinToString("") { "input_player${it}_btn_a = \"0\"\n" }, text)
    }

    @Test
    fun `RetroArch files are read as key and value, skipping anything else`() {
        val config = parseRetroArchConfig(listOf("corename = \"Snes9x 2005\"", "# note", "  display_version=\"1.0\"  ", "bad line"))
        assertEquals(mapOf("corename" to "Snes9x 2005", "display_version" to "1.0"), config)
    }
}
