package com.emebesoft.retroemebe.data.retroarch

/*
 * The text RetroEmebe reads and writes for RetroArch: retroarch.cfg lines, remap files and the
 * way the settings are kept. Pure functions, without Android or files, so they can be unit-tested.
 */

/** Controller set-up as kept in the settings: one "key=binding" per line. */
internal fun encodeBindings(bindings: Map<String, String>): String =
    bindings.entries.joinToString("\n") { "${it.key}=${it.value}" }

internal fun decodeBindings(text: String?): Map<String, String> =
    text.orEmpty().lines().mapNotNull { line ->
        val key = line.substringBefore('=', "")
        val value = line.substringAfter('=', "")
        if (key.isBlank() || value.isBlank()) null else key to value
    }.toMap()

/** A system's remap as kept in the settings: "FROM:TO" pairs separated by commas. */
internal fun encodeRemap(remap: ButtonRemap): String =
    remap.entries.joinToString(",") { "${it.key.name}:${it.value.name}" }

/** Unknown buttons and buttons sent to themselves are left out. */
internal fun decodeRemap(text: String?): ButtonRemap {
    if (text.isNullOrEmpty()) return emptyMap()
    return text.split(',').mapNotNull { pair ->
        val from = RetroPadButton.entries.firstOrNull { it.name == pair.substringBefore(':') }
        val to = RetroPadButton.entries.firstOrNull { it.name == pair.substringAfter(':') }
        if (from != null && to != null && from != to) from to to else null
    }.toMap()
}

/**
 * The retroarch.cfg lines for [config], on top of the controller set-up ([bindings]). A button
 * that was set by RetroEmebe ([previous]) and is now unset is written as "nul", so RetroArch
 * falls back to the controller's own profile.
 */
internal fun retroArchConfigValues(
    bindings: Map<String, String>,
    config: ControlsConfig,
    previous: ControlsConfig?,
): MutableMap<String, String> {
    // The controller set-up first: the coin button below may change its Select.
    val values = bindings.toMutableMap()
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

/** The lines of a retroarch.cfg with the [values] replaced in place, and the missing ones added at the end. */
internal fun patchedConfigLines(lines: List<String>, values: Map<String, String>): List<String> {
    val pending = values.toMutableMap()
    val patched = lines.map { line ->
        val key = line.substringBefore('=', "").trim()
        val value = pending.remove(key)
        if (value != null) "$key = \"$value\"" else line
    }.toMutableList()
    pending.forEach { (key, value) -> patched += "$key = \"$value\"" }
    return patched
}

/** A RetroArch remap file: the same remap for the first four players. Buttons not listed keep their own function. */
internal fun remapFileText(remap: ButtonRemap): String = buildString {
    for (player in 1..4) {
        for ((from, to) in remap) appendLine("input_player${player}_btn_${from.key} = \"${to.id}\"")
    }
}

/** The `key = "value"` lines of a RetroArch file (retroarch.cfg, a core's .info). */
internal fun parseRetroArchConfig(lines: List<String>): Map<String, String> {
    val line = Regex("""^([A-Za-z0-9_]+)\s*=\s*"(.*)"$""")
    return lines.mapNotNull { text ->
        val match = line.matchEntire(text.trim()) ?: return@mapNotNull null
        match.groupValues[1] to match.groupValues[2]
    }.toMap()
}
