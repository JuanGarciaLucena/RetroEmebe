package com.emebesoft.retroemebe.data

import android.content.Context
import android.os.Environment
import com.emebesoft.retroemebe.GameSystem
import java.io.File

/**
 * RetroPad buttons, as RetroArch names them (SNES layout: B is the bottom face button).
 * [id] is the value RetroArch writes in remap files; [key] is the end of the remap key.
 */
internal enum class RetroPadButton(val id: Int, val key: String, val label: String) {
    B(0, "b", "B (abajo)"),
    A(8, "a", "A (derecha)"),
    Y(1, "y", "Y (izquierda)"),
    X(9, "x", "X (arriba)"),
    L(10, "l", "L1"),
    R(11, "r", "R1"),
    L2(12, "l2", "L2"),
    R2(13, "r2", "R2"),
    L3(14, "l3", "L3"),
    R3(15, "r3", "R3"),
    SELECT(2, "select", "Select"),
    START(3, "start", "Start"),
}

/** RetroArch's menu combos (input_menu_toggle_gamepad_combo). [UNCHANGED] leaves RetroArch's own. */
internal enum class MenuCombo(val value: Int?, val label: String) {
    UNCHANGED(null, "Sin cambios (el de RetroArch)"),
    NONE(0, "Ninguno"),
    L3_R3(2, "L3 + R3"),
    L1_R1_START_SELECT(3, "L1 + R1 + Start + Select"),
    START_SELECT(4, "Start + Select"),
    L1_R1(6, "L1 + R1"),
    HOLD_START(7, "Mantener Start 2 segundos"),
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

/**
 * Keeps the controller settings and writes them into RetroArch's own files: its retroarch.cfg
 * (a backup of the original is kept next to it) and remap files (.rmp) per system.
 *
 * RetroArch rewrites its config when it closes, so the settings are written again every time a
 * game is launched from RetroEmebe ([applyBeforeLaunch]).
 */
internal class RetroArchControls(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("controls", Context.MODE_PRIVATE)

    fun config(): ControlsConfig = ControlsConfig(
        coin = button(KEY_COIN),
        hotkey = button(KEY_HOTKEY),
        exit = button(KEY_EXIT),
        save = button(KEY_SAVE),
        load = button(KEY_LOAD),
        menuCombo = preferences.getString(KEY_COMBO, null)
            ?.let { name -> MenuCombo.entries.firstOrNull { it.name == name } } ?: MenuCombo.UNCHANGED,
    )

    /** Player 1 buttons from the controller set-up, as retroarch.cfg lines (key to binding). */
    fun bindings(): Map<String, String> =
        preferences.getString(KEY_BINDINGS, null).orEmpty().lines().mapNotNull { line ->
            val key = line.substringBefore('=', "")
            val value = line.substringAfter('=', "")
            if (key.isBlank() || value.isBlank()) null else key to value
        }.toMap()

    /** Keeps the controller set-up; [saveConfig] writes it into RetroArch with the rest. */
    fun saveBindings(bindings: Map<String, String>) {
        preferences.edit()
            .putString(KEY_BINDINGS, bindings.entries.joinToString("\n") { "${it.key}=${it.value}" })
            .commit()
    }

    /** The retroarch.cfg files that will be changed, one per RetroArch installed. */
    fun configFiles(): List<File> = retroPackages.map(::filesDir).filter { it.isDirectory }.map { File(it, CONFIG) }

    /**
     * Saves [config] and writes it into every RetroArch found.
     * Returns null when it was written, or a message explaining why it could not be.
     */
    fun saveConfig(config: ControlsConfig): String? {
        val previous = config()
        preferences.edit()
            .putInt(KEY_COIN, config.coin ?: NONE)
            .putInt(KEY_HOTKEY, config.hotkey ?: NONE)
            .putInt(KEY_EXIT, config.exit ?: NONE)
            .putInt(KEY_SAVE, config.save ?: NONE)
            .putInt(KEY_LOAD, config.load ?: NONE)
            .putString(KEY_COMBO, config.menuCombo.name)
            .putBoolean(KEY_CONFIGURED, true)
            .commit()
        val files = configFiles()
        if (files.isEmpty()) return "No se encontró la carpeta de RetroArch (Android/data/com.retroarch/files)."
        val values = configValues(config, previous)
        return files.firstNotNullOfOrNull { file -> runCatching { patch(file, values) }.exceptionOrNull() }
            ?.let { "No se pudo escribir en ${it.message ?: "la configuración de RetroArch"}." }
    }

    /** Writes the settings again into the RetroArch about to open; RetroArch may have overwritten them. */
    fun applyBeforeLaunch(packageName: String) {
        if (!preferences.getBoolean(KEY_CONFIGURED, false) && !hasRemaps()) return
        val directory = filesDir(packageName)
        if (!directory.isDirectory) return
        val values = if (preferences.getBoolean(KEY_CONFIGURED, false)) configValues(config(), null) else mutableMapOf<String, String>()
        if (hasRemaps()) values["auto_remaps_enable"] = "true"
        runCatching { patch(File(directory, CONFIG), values) }
    }

    fun remap(systemId: String): ButtonRemap {
        val saved = preferences.getString(remapKey(systemId), null) ?: return emptyMap()
        return saved.split(',').mapNotNull { pair ->
            val from = RetroPadButton.entries.firstOrNull { it.name == pair.substringBefore(':') }
            val to = RetroPadButton.entries.firstOrNull { it.name == pair.substringAfter(':') }
            if (from != null && to != null && from != to) from to to else null
        }.toMap()
    }

    /**
     * Saves the remap of [system], which runs with [core], and writes it as a RetroArch remap file
     * for the games of its folder. An empty remap removes the file.
     * Returns the path written (or removed), or throws when it could not be written.
     */
    fun saveRemap(system: GameSystem, core: String, remap: ButtonRemap): String {
        val changes = remap.filter { (from, to) -> from != to }
        val editor = preferences.edit()
        if (changes.isEmpty()) editor.remove(remapKey(system.id))
        else editor.putString(remapKey(system.id), changes.entries.joinToString(",") { "${it.key.name}:${it.value.name}" })
        editor.commit()

        val packages = retroPackages.filter { filesDir(it).isDirectory }
        if (packages.isEmpty()) error("no se encontró la carpeta de RetroArch")
        var written = ""
        for (packageName in packages) {
            val directory = File(remapsDir(packageName), coreName(core, packageName))
            // RetroArch loads a remap named like the folder that holds the game ("content directory" remap).
            val file = File(directory, File(system.folder).name + ".rmp")
            if (changes.isEmpty()) {
                file.delete()
            } else {
                directory.mkdirs()
                file.writeText(remapText(changes))
                val config = File(filesDir(packageName), CONFIG)
                patch(config, mutableMapOf("auto_remaps_enable" to "true"))
            }
            written = file.path
        }
        return written
    }

    private fun hasRemaps(): Boolean = preferences.all.keys.any { it.startsWith(REMAP_PREFIX) }

    private fun button(key: String): Int? = preferences.getInt(key, NONE).takeIf { it != NONE }

    /**
     * The retroarch.cfg lines for [config]. A button that was set by RetroEmebe ([previous]) and is
     * now unset is written as "nul", so RetroArch falls back to the controller's own profile.
     */
    private fun configValues(config: ControlsConfig, previous: ControlsConfig?): MutableMap<String, String> {
        // The controller set-up first: the coin button below may change its Select.
        val values = bindings().toMutableMap()
        fun put(key: String, value: Int?, before: Int?) {
            when {
                value != null -> values[key] = value.toString()
                before != null -> values[key] = "nul"
            }
        }
        // Without the hotkey, exit/save/load would act on a single press of their button.
        val hotkey = config.hotkey
        put("input_player1_select_btn", config.coin, previous?.coin)
        put("input_enable_hotkey_btn", hotkey, previous?.hotkey)
        put("input_exit_emulator_btn", config.exit.takeIf { hotkey != null }, previous?.exit)
        put("input_save_state_btn", config.save.takeIf { hotkey != null }, previous?.save)
        put("input_load_state_btn", config.load.takeIf { hotkey != null }, previous?.load)
        if (hotkey != null && config.exit != null) values["quit_press_twice"] = "false"
        config.menuCombo.value?.let { values["input_menu_toggle_gamepad_combo"] = it.toString() }
        return values
    }

    /** Replaces (or adds) the [values] lines of a retroarch.cfg, keeping a copy of the original once. */
    private fun patch(file: File, values: Map<String, String>) {
        if (values.isEmpty()) return
        val backup = File(file.parentFile, "$CONFIG.retroemebe-original")
        if (file.isFile && !backup.exists()) file.copyTo(backup)
        val pending = values.toMutableMap()
        val lines = (if (file.isFile) file.readLines() else emptyList()).map { line ->
            val key = line.substringBefore('=', "").trim()
            val value = pending.remove(key)
            if (value != null) "$key = \"$value\"" else line
        }.toMutableList()
        pending.forEach { (key, value) -> lines += "$key = \"$value\"" }
        val temp = File(file.parentFile, "$CONFIG.retroemebe-tmp")
        temp.writeText(lines.joinToString("\n", postfix = "\n"))
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }

    /** The same remap for the first four players. Buttons not listed keep their own function. */
    private fun remapText(remap: ButtonRemap): String = buildString {
        for (player in 1..4) {
            for ((from, to) in remap) appendLine("input_player${player}_btn_${from.key} = \"${to.id}\"")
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
        File(Environment.getExternalStorageDirectory(), "Android/data/$packageName/files")

    private fun remapKey(systemId: String) = REMAP_PREFIX + systemId

    private companion object {
        const val CONFIG = "retroarch.cfg"
        const val NONE = -1
        const val KEY_COIN = "coin"
        const val KEY_HOTKEY = "hotkey"
        const val KEY_EXIT = "exit"
        const val KEY_SAVE = "save"
        const val KEY_LOAD = "load"
        const val KEY_COMBO = "menuCombo"
        const val KEY_CONFIGURED = "configured"
        const val KEY_BINDINGS = "bindings"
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
    val line = Regex("""^([A-Za-z0-9_]+)\s*=\s*"(.*)"$""")
    return runCatching {
        file.readLines().mapNotNull { text ->
            val match = line.matchEntire(text.trim()) ?: return@mapNotNull null
            match.groupValues[1] to match.groupValues[2]
        }.toMap()
    }.getOrDefault(emptyMap())
}
