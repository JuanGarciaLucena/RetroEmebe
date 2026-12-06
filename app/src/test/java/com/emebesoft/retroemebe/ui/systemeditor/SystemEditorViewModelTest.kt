package com.emebesoft.retroemebe.ui.systemeditor

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import androidx.lifecycle.SavedStateHandle
import com.emebesoft.retroemebe.data.SystemOverride
import com.emebesoft.retroemebe.testing.FakeRetroArchCores
import com.emebesoft.retroemebe.testing.FakeSystemRepository
import com.emebesoft.retroemebe.testing.MainDispatcherRule
import com.emebesoft.retroemebe.testing.detectedSystem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SystemEditorViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val repository = FakeSystemRepository(systems = listOf(detectedSystem("snes")))

    private fun editor(
        savedState: SavedStateHandle = SavedStateHandle(),
        cores: Map<String, String> = emptyMap(),
    ) = SystemEditorViewModel(savedState, repository, FakeRetroArchCores(cores), main.dispatcher)

    private fun SystemEditorViewModel.type(field: SystemField, value: String) {
        onIntent(SystemEditorIntent.EditField(field))
        onIntent(SystemEditorIntent.SubmitField(value))
    }

    @Test
    fun `opening a system shows its values and the core RetroArch used`() {
        val editor = editor(cores = mapOf("snes" to "snes9x2005"))

        editor.onIntent(SystemEditorIntent.Open("snes"))

        val state = editor.state.value
        assertEquals("snes", state.systemId)
        assertEquals("/roms/snes", state.folder)
        assertEquals("Super Nintendo", state.name)
        assertEquals("snes9x", state.core)
        assertEquals("snes9x2005", state.detectedCore)
        assertFalse(state.customized)
    }

    @Test
    fun `opening a system that no longer exists closes the editor`() = runTest {
        val editor = editor()

        editor.onIntent(SystemEditorIntent.Open("n64"))

        assertEquals(SystemEditorEffect.Closed, editor.effects.first())
    }

    @Test
    fun `a typed value is trimmed and closes the field`() {
        val editor = editor()
        editor.onIntent(SystemEditorIntent.Open("snes"))

        editor.type(SystemField.NAME, "  SNES  ")

        assertEquals("SNES", editor.state.value.name)
        assertNull(editor.state.value.editingField)
    }

    @Test
    fun `only what differs from the defaults is saved`() = runTest {
        val editor = editor()
        editor.onIntent(SystemEditorIntent.Open("snes"))
        editor.type(SystemField.NAME, "SNES")

        editor.onIntent(SystemEditorIntent.Save)

        assertEquals(listOf("snes" to SystemOverride(name = "SNES")), repository.savedOverrides)
        assertEquals(SystemEditorEffect.Saved("snes"), editor.effects.first())
    }

    @Test
    fun `saving the defaults removes the adjustments`() {
        val editor = editor()
        editor.onIntent(SystemEditorIntent.Open("snes"))

        editor.onIntent(SystemEditorIntent.Save)

        assertEquals(listOf("snes" to null), repository.savedOverrides)
    }

    @Test
    fun `invalid values show an error and save nothing`() {
        val editor = editor()
        editor.onIntent(SystemEditorIntent.Open("snes"))

        editor.type(SystemField.NAME, " ")
        editor.onIntent(SystemEditorIntent.Save)
        assertEquals(UiText.res(R.string.system_editor_error_name), editor.state.value.error)

        editor.type(SystemField.NAME, "SNES")
        editor.type(SystemField.EXTENSIONS, "sfc, s*c")
        editor.onIntent(SystemEditorIntent.Save)
        assertEquals(UiText.res(R.string.system_editor_error_extensions), editor.state.value.error)

        editor.type(SystemField.EXTENSIONS, "sfc")
        editor.type(SystemField.CORE, "snes 9x")
        editor.onIntent(SystemEditorIntent.Save)
        assertEquals(UiText.res(R.string.system_editor_error_core_invalid), editor.state.value.error)

        assertTrue(repository.savedOverrides.isEmpty())
    }

    @Test
    fun `a core can be given as the path of its file`() {
        val editor = editor()
        editor.onIntent(SystemEditorIntent.Open("snes"))
        editor.type(SystemField.CORE, "/data/cores/snes9x_libretro_android.so")

        editor.onIntent(SystemEditorIntent.Save)

        assertNull(editor.state.value.error)
        assertEquals("/data/cores/snes9x_libretro_android.so", repository.savedOverrides.single().second?.core)
    }

    @Test
    fun `a storage failure is shown and the editor stays open`() {
        repository.saveSucceeds = false
        val editor = editor()
        editor.onIntent(SystemEditorIntent.Open("snes"))
        editor.type(SystemField.NAME, "SNES")

        editor.onIntent(SystemEditorIntent.Save)

        assertEquals(UiText.res(R.string.system_editor_error_save), editor.state.value.error)
    }

    @Test
    fun `resetting goes back to the defaults`() = runTest {
        repository.overrides["snes"] = SystemOverride(name = "SNES")
        val editor = editor()
        editor.onIntent(SystemEditorIntent.Open("snes"))
        assertTrue(editor.state.value.customized)

        editor.onIntent(SystemEditorIntent.ResetDefaults)

        assertEquals(listOf("snes" to null), repository.savedOverrides)
        assertEquals(SystemEditorEffect.Saved("snes"), editor.effects.first())
    }

    @Test
    fun `the form survives the app being closed by the system`() {
        val savedState = SavedStateHandle()
        val before = editor(savedState)
        before.onIntent(SystemEditorIntent.Open("snes"))
        before.type(SystemField.NAME, "Mi SNES")

        // Android recreates the ViewModel with the same SavedStateHandle.
        val after = editor(savedState)

        assertEquals("snes", after.state.value.systemId)
        assertEquals("Mi SNES", after.state.value.name)
        assertEquals("snes9x", after.state.value.core)
    }
}
