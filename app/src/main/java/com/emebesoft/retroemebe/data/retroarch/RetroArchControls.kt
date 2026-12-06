package com.emebesoft.retroemebe.data.retroarch

import com.emebesoft.retroemebe.data.CachedPreferences
import com.emebesoft.retroemebe.data.sharedStorage
import com.emebesoft.retroemebe.BuildConfig
import androidx.annotation.StringRes
// Aliased: RetroPadButton has an entry called R, which would hide the app's R inside the enum.
import com.emebesoft.retroemebe.R as AppR
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextException
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.emebesoft.retroemebe.model.GameSystem
import java.io.File

/**
 * RetroPad buttons, as RetroArch names them (SNES layout: B is the bottom face button).
 * [id] is the value RetroArch writes in remap files; [key] is the end of the remap key.
 */
internal enum class RetroPadButton(val id: Int, val key: String, @StringRes val label: Int) {
    B(0, "b", AppR.string.retroarch_button_b),
    A(8, "a", AppR.string.retroarch_button_a),
    Y(1, "y", AppR.string.retroarch_button_y),
    X(9, "x", AppR.string.retroarch_button_x),
    L(10, "l", AppR.string.retroarch_button_l1),
    R(11, "r", AppR.string.retroarch_button_r1),
    L2(12, "l2", AppR.string.retroarch_button_l2),
    R2(13, "r2", AppR.string.retroarch_button_r2),
    L3(14, "l3", AppR.string.retroarch_button_l3),
    R3(15, "r3", AppR.string.retroarch_button_r3),
    SELECT(2, "select", AppR.string.retroarch_button_select),
    START(3, "start", AppR.string.retroarch_button_start),
}

/** RetroArch's menu combos (input_menu_toggle_gamepad_combo). [UNCHANGED] leaves RetroArch's own. */
internal enum class MenuCombo(val value: Int?, @StringRes val label: Int) {
    UNCHANGED(null, AppR.string.retroarch_combo_unchanged),
    NONE(0, AppR.string.retroarch_combo_none),
    L3_R3(2, AppR.string.retroarch_combo_l3_r3),
    L1_R1_START_SELECT(3, AppR.string.retroarch_combo_l1_r1_start_select),
    START_SELECT(4, AppR.string.retroarch_combo_start_select),
    L1_R1(6, AppR.string.retroarch_combo_l1_r1),
    HOLD_START(7, AppR.string.retroarch_combo_hold_start),
}

/**
 * Controller settings RetroEmebe writes into RetroArch. Buttons are Android key codes, which is
 * how RetroArch for Android numbers gamepad buttons; null leaves RetroArch's own binding.
 * Exit, save and load only work together with [hotkey] (hold it, then press the other button).
 */
internal data class ControlsConfig(
    val coin: Int? = null,
    val hotkey: Int? = null,
    val exit: Int? = null,
    val save: Int? = null,
    val load: Int? = null,
    val menuCombo: MenuCombo = MenuCombo.UNCHANGED,
)

/** A remap of one system: which RetroPad button each physical one sends. Only changed buttons. */
internal typealias ButtonRemap = Map<RetroPadButton, RetroPadButton>

// One DataStore per file: the first time it brings over the old SharedPreferences "controls".
private val Context.controlsStore: DataStore<Preferences> by preferencesDataStore(
    name = "controls",
    produceMigrations = { context -> listOf(SharedPreferencesMigration(context, "controls")) },
)

/**
 * Keeps the controller settings and writes them into RetroArch's own files: its retroarch.cfg
 * (a backup of the original is kept next to it) and remap files (.rmp) per system.
 *
 * RetroArch rewrites its config when it closes, so the settings are written again every time a
 * game is launched from RetroEmebe ([applyBeforeLaunch]).
 */
internal class RetroArchControls(context: Context) {
    private val preferences = CachedPreferences(context.applicationContext.controlsStore)

    fun config(): ControlsConfig = ControlsConfig(
        coin = button(KEY_COIN),
        hotkey = button(KEY_HOTKEY),
        exit = button(KEY_EXIT),
        save = button(KEY_SAVE),
        load = button(KEY_LOAD),
        menuCombo = preferences.current()[KEY_COMBO]
            ?.let { name -> MenuCombo.entries.firstOrNull { it.name == name } } ?: MenuCombo.UNCHANGED,
    )

    /** Player 1 buttons from the controller set-up, as retroarch.cfg lines (key to binding). */
    fun bindings(): Map<String, String> = decodeBindings(preferences.current()[KEY_BINDINGS])

    /** Keeps the controller set-up; [saveConfig] writes it into RetroArch with the rest. */
    fun saveBindings(bindings: Map<String, String>) {
        preferences.edit { it[KEY_BINDINGS] = encodeBindings(bindings) }
    }

    /** The retroarch.cfg files that will be changed, one per RetroArch installed. */
    fun configFiles(): List<File> = retroPackages.map(::filesDir).filter { it.isDirectory }.map { File(it, CONFIG) }

    /**
     * Saves [config] and writes it into every RetroArch found.
     * Returns null when it was written, or a message explaining why it could not be.
     */
    fun saveConfig(config: ControlsConfig): UiText? {
        if (!BuildConfig.RETROARCH_CONFIG) return null
        val previous = config()
        preferences.edit {
            it[KEY_COIN] = config.coin ?: NONE
            it[KEY_HOTKEY] = config.hotkey ?: NONE
            it[KEY_EXIT] = config.exit ?: NONE
            it[KEY_SAVE] = config.save ?: NONE
            it[KEY_LOAD] = config.load ?: NONE
            it[KEY_COMBO] = config.menuCombo.name
            it[KEY_CONFIGURED] = true
        }
        val files = configFiles()
        if (files.isEmpty()) return UiText.res(AppR.string.retroarch_error_not_found)
        val values = retroArchConfigValues(bindings(), config, previous)
        return files.firstNotNullOfOrNull { file -> runCatching { patch(file, values) }.exceptionOrNull() }
            ?.let { failure ->
                val where = failure.message?.let(UiText::Raw) ?: UiText.res(AppR.string.retroarch_config_name)
                UiText.res(AppR.string.retroarch_error_write, where)
            }
    }

    /** Writes the settings again into the RetroArch about to open; RetroArch may have overwritten them. */
    fun applyBeforeLaunch(packageName: String) {
        if (!BuildConfig.RETROARCH_CONFIG) return
        if (!configured() && !hasRemaps()) return
        val directory = filesDir(packageName)
        if (!directory.isDirectory) return
        val values = if (configured()) retroArchConfigValues(bindings(), config(), null) else mutableMapOf<String, String>()
        if (hasRemaps()) values["auto_remaps_enable"] = "true"
        runCatching { patch(File(directory, CONFIG), values) }
    }

    fun remap(systemId: String): ButtonRemap = decodeRemap(preferences.current()[remapKey(systemId)])

    /**
     * Saves the remap of [system], which runs with [core], and writes it as a RetroArch remap file
     * for the games of its folder. An empty remap removes the file.
     * Returns the path written (or removed), or throws when it could not be written.
     */
    fun saveRemap(system: GameSystem, core: String, remap: ButtonRemap): String {
        if (!BuildConfig.RETROARCH_CONFIG) throw UiTextException(UiText.res(AppR.string.retroarch_error_version))
        val changes = remap.filter { (from, to) -> from != to }
        preferences.edit { editor ->
            if (changes.isEmpty()) {
                editor.remove(remapKey(system.id))
            } else {
                editor[remapKey(system.id)] = encodeRemap(changes)
            }
        }

        val packages = retroPackages.filter { filesDir(it).isDirectory }
        if (packages.isEmpty()) throw UiTextException(UiText.res(AppR.string.retroarch_error_folder))
        var written = ""
        for (packageName in packages) {
            val directory = File(remapsDir(packageName), coreName(core, packageName))
            // RetroArch loads a remap named like the folder that holds the game ("content directory" remap).
            val file = File(directory, File(system.folder).name + ".rmp")
            if (changes.isEmpty()) {
                file.delete()
            } else {
                directory.mkdirs()
                file.writeText(remapFileText(changes))
                val config = File(filesDir(packageName), CONFIG)
                patch(config, mutableMapOf("auto_remaps_enable" to "true"))
            }
            written = file.path
        }
        return written
    }

    private fun hasRemaps(): Boolean = preferences.current().asMap().keys.any { it.name.startsWith(REMAP_PREFIX) }

    private fun configured(): Boolean = preferences.current()[KEY_CONFIGURED] ?: false

    private fun button(key: Preferences.Key<Int>): Int? = (preferences.current()[key] ?: NONE).takeIf { it != NONE }

    /** Replaces (or adds) the [values] lines of a retroarch.cfg, keeping a copy of the original once. */
    private fun patch(file: File, values: Map<String, String>) {
        if (values.isEmpty()) return
        val backup = File(file.parentFile, "$CONFIG.retroemebe-original")
        if (file.isFile && !backup.exists()) file.copyTo(backup)
        val lines = patchedConfigLines(if (file.isFile) file.readLines() else emptyList(), values)
        val temp = File(file.parentFile, "$CONFIG.retroemebe-tmp")
        temp.writeText(lines.joinToString("\n", postfix = "\n"))
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }

    private fun remapsDir(packageName: String): File {
        val config = readRetroArchConfig(File(filesDir(packageName), CONFIG))
        config["input_remapping_directory"]?.takeIf { it.startsWith('/') }?.let { return File(it) }
        return File(filesDir(packageName), "config/remaps")
    }

    /**
     * The name RetroArch gives the remap folder of a core: the core's display name ("Snes9x 2005"),
     * read from its .info file when it can be reached, otherwise from a table of common cores.
     */
    private fun coreName(core: String, packageName: String): String {
        val id = File(core).name.removeSuffix(".so").removeSuffix("_android").removeSuffix("_libretro")
        val infoDir = readRetroArchConfig(File(filesDir(packageName), CONFIG))["libretro_info_path"]
            ?.takeIf { it.startsWith('/') }
        val fromInfo = infoDir?.let { File(it, "${id}_libretro.info") }
            ?.takeIf { it.isFile && it.canRead() }
            ?.let { file -> runCatching { readRetroArchConfig(file)["corename"] }.getOrNull() }
        return fromInfo?.takeIf { it.isNotBlank() } ?: coreDisplayNames[id] ?: id
    }

    private fun filesDir(packageName: String): File =
        File(sharedStorage(), "Android/data/$packageName/files")

    private fun remapKey(systemId: String) = stringPreferencesKey(REMAP_PREFIX + systemId)

    private companion object {
        const val CONFIG = "retroarch.cfg"
        const val NONE = -1
        val KEY_COIN = intPreferencesKey("coin")
        val KEY_HOTKEY = intPreferencesKey("hotkey")
        val KEY_EXIT = intPreferencesKey("exit")
        val KEY_SAVE = intPreferencesKey("save")
        val KEY_LOAD = intPreferencesKey("load")
        val KEY_COMBO = stringPreferencesKey("menuCombo")
        val KEY_CONFIGURED = booleanPreferencesKey("configured")
        val KEY_BINDINGS = stringPreferencesKey("bindings")
        const val REMAP_PREFIX = "remap_"

        val coreDisplayNames = mapOf(
            "snes9x" to "Snes9x",
            "snes9x2005" to "Snes9x 2005",
            "snes9x2005_plus" to "Snes9x 2005 Plus",
            "snes9x2010" to "Snes9x 2010",
            "bsnes" to "bsnes",
            "genesis_plus_gx" to "Genesis Plus GX",
            "picodrive" to "PicoDrive",
            "smsplus" to "SMS Plus GX",
            "gearsystem" to "Gearsystem",
            "fceumm" to "FCEUmm",
            "nestopia" to "Nestopia",
            "mesen" to "Mesen",
            "quicknes" to "QuickNES",
            "gambatte" to "Gambatte",
            "sameboy" to "SameBoy",
            "gearboy" to "Gearboy",
            "mgba" to "mGBA",
            "gpsp" to "gpSP",
            "vba_next" to "VBA Next",
            "vbam" to "VBA-M",
            "mupen64plus_next" to "Mupen64Plus-Next",
            "parallel_n64" to "ParaLLEl N64",
            "melonds" to "melonDS",
            "desmume" to "DeSmuME",
            "desmume2015" to "DeSmuME 2015",
            "mednafen_pce_fast" to "Beetle PCE Fast",
            "mednafen_pce" to "Beetle PCE",
            "mednafen_supergrafx" to "Beetle SuperGrafx",
            "pcsx_rearmed" to "PCSX-ReARMed",
            "swanstation" to "SwanStation",
            "mednafen_psx" to "Beetle PSX",
            "mednafen_psx_hw" to "Beetle PSX HW",
            "ppsspp" to "PPSSPP",
            "fbneo" to "FinalBurn Neo",
            "fbalpha2012" to "FB Alpha 2012",
            "mame2003_plus" to "MAME 2003-Plus",
            "mame2003" to "MAME 2003 (0.78)",
            "mame2010" to "MAME 2010",
            "mame2015" to "MAME 2015",
            "mednafen_ngp" to "Beetle NeoPop",
            "race" to "RACE",
            "mednafen_wswan" to "Beetle WonderSwan",
            "stella" to "Stella",
            "stella2014" to "Stella 2014",
            "prosystem" to "ProSystem",
            "handy" to "Handy",
            "mednafen_lynx" to "Beetle Lynx",
            "bluemsx" to "blueMSX",
            "fmsx" to "fMSX",
            "yabause" to "Yabause",
            "mednafen_saturn" to "Beetle Saturn",
            "flycast" to "Flycast",
        )
    }
}

/** Lines like: key = "value". Also reads core .info files, which use the same format. */
internal fun readRetroArchConfig(file: File): Map<String, String> {
    if (!file.isFile || !file.canRead()) return emptyMap()
    return runCatching { parseRetroArchConfig(file.readLines()) }.getOrDefault(emptyMap())
}
