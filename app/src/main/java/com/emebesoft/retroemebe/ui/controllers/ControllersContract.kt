package com.emebesoft.retroemebe.ui.controllers

import android.view.KeyEvent
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.data.ButtonRemap
import com.emebesoft.retroemebe.data.ControlsConfig
import com.emebesoft.retroemebe.data.MenuCombo
import com.emebesoft.retroemebe.data.RetroPadButton

internal enum class ControllersStep { Home, Wizard, Test, Capture, Combo, Systems, Remap }

/** Settings that take one button of the controller. */
internal enum class ControlTarget(val title: String, val needsHotkey: Boolean = false) {
    COIN("Botón de moneda"),
    HOTKEY("Botón de atajos"),
    EXIT("Salir del juego", needsHotkey = true),
    SAVE("Guardar partida", needsHotkey = true),
    LOAD("Cargar partida", needsHotkey = true),
}

/**
 * The inputs the set-up asks for, in order. [key] is the RetroArch name of the RetroPad button
 * (SNES layout: its B is the bottom face button); the hotkey has none, it is saved apart.
 */
internal enum class PadInput(val label: String, val key: String?, val stick: String? = null) {
    UP("Cruceta arriba", "up"),
    DOWN("Cruceta abajo", "down"),
    LEFT("Cruceta izquierda", "left"),
    RIGHT("Cruceta derecha", "right"),
    SOUTH("Botón inferior (A en Xbox)", "b"),
    EAST("Botón derecho (B en Xbox)", "a"),
    WEST("Botón izquierdo (X en Xbox)", "y"),
    NORTH("Botón superior (Y en Xbox)", "x"),
    L1("Botón superior izquierdo (LB)", "l"),
    R1("Botón superior derecho (RB)", "r"),
    L2("Gatillo izquierdo (LT)", "l2"),
    R2("Gatillo derecho (RT)", "r2"),
    L3("Pulsar el stick izquierdo", "l3"),
    R3("Pulsar el stick derecho", "r3"),
    LS_UP("Stick izquierdo hacia arriba", null, "l_y"),
    LS_LEFT("Stick izquierdo hacia la izquierda", null, "l_x"),
    RS_UP("Stick derecho hacia arriba", null, "r_y"),
    RS_LEFT("Stick derecho hacia la izquierda", null, "r_x"),
    SELECT("Select / Vista", "select"),
    START("Start / Menú", "start"),
    HOTKEY("Botón de atajos", null);

    /** retroarch.cfg key for a button or hat binding. */
    val configKey: String? get() = key?.let { "input_player1_${it}_btn" }

    /** retroarch.cfg key for an axis binding (analog triggers). */
    val axisKey: String? get() = key?.let { "input_player1_${it}_axis" }

    /**
     * The two retroarch.cfg keys of a stick axis: the direction asked (up or left, which RetroArch
     * calls "minus") and the opposite one, which is the same axis the other way.
     */
    val stickKeys: Pair<String, String>? get() = stick?.let { "input_player1_${it}_minus_axis" to "input_player1_${it}_plus_axis" }
}

internal data class ControllerInfo(val name: String, val vendorId: Int, val productId: Int)

internal data class PressedKey(val binding: String, val device: String) {
    val name: String get() = bindingName(binding)
}

internal data class ControllersState(
    val step: ControllersStep = ControllersStep.Home,
    val config: ControlsConfig = ControlsConfig(),
    val controllers: List<ControllerInfo> = emptyList(),
    /** The retroarch.cfg files that will be changed; empty when RetroArch was not found. */
    val configPaths: List<String> = emptyList(),
    val capturing: ControlTarget? = null,
    /** Bindings held down right now. */
    val pressed: Set<String> = emptySet(),
    val history: List<PressedKey> = emptyList(),
    /** Controller being set up; null until its first button is pressed. */
    val wizardDevice: String? = null,
    val wizardIndex: Int = 0,
    val wizardBindings: Map<PadInput, String> = emptyMap(),
    val systems: List<GameSystem> = emptyList(),
    val remapSystem: GameSystem? = null,
    val remapCore: String? = null,
    val remap: ButtonRemap = emptyMap(),
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
) {
    fun value(target: ControlTarget): Int? = when (target) {
        ControlTarget.COIN -> config.coin
        ControlTarget.HOTKEY -> config.hotkey
        ControlTarget.EXIT -> config.exit
        ControlTarget.SAVE -> config.save
        ControlTarget.LOAD -> config.load
    }

    /** The input the set-up is waiting for; null once every input has been asked. */
    val wizardInput: PadInput? get() = if (wizardDevice == null) null else PadInput.entries.getOrNull(wizardIndex)

    val wizardDone: Boolean get() = wizardDevice != null && wizardIndex >= PadInput.entries.size

    /** What the physical [button] sends in the system being remapped. */
    fun target(button: RetroPadButton): RetroPadButton = remap[button] ?: button

    /** The hotkey shares a button with the coin: that button would do both. */
    val hotkeyClash: Boolean get() = config.hotkey != null && config.hotkey == config.coin

    /** Whether the controller's buttons go to this screen instead of moving the focus. */
    val listening: Boolean
        get() = step == ControllersStep.Test || step == ControllersStep.Capture ||
            (step == ControllersStep.Wizard && !wizardDone)
}

internal sealed interface ControllersIntent {
    data object Open : ControllersIntent
    data object Back : ControllersIntent
    data object StartWizard : ControllersIntent
    data object SaveWizard : ControllersIntent
    data object StartTest : ControllersIntent
    data class Pad(val event: PadEvent) : ControllersIntent
    data class Capture(val target: ControlTarget) : ControllersIntent
    data class Clear(val target: ControlTarget) : ControllersIntent
    data object ChooseCombo : ControllersIntent
    data class SetCombo(val combo: MenuCombo) : ControllersIntent
    data object OpenSystems : ControllersIntent
    data class OpenRemap(val systemId: String) : ControllersIntent
    data class CycleButton(val button: RetroPadButton) : ControllersIntent
    data object SwapAB : ControllersIntent
    data object SwapXY : ControllersIntent
    data object ResetRemap : ControllersIntent
    data object SaveRemap : ControllersIntent
}

internal sealed interface ControllersEffect {
    data object Closed : ControllersEffect
}

/** Holding a button this long skips an input in the set-up, or leaves the test with B. */
internal const val HOLD_MS = 1500L

/** Short name of a controller button: "A", "L1", "SELECT"… */
internal fun buttonName(keyCode: Int): String = when (keyCode) {
    KeyEvent.KEYCODE_BUTTON_A -> "A"
    KeyEvent.KEYCODE_BUTTON_B -> "B"
    KeyEvent.KEYCODE_BUTTON_X -> "X"
    KeyEvent.KEYCODE_BUTTON_Y -> "Y"
    KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
    KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
    KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
    KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
    KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
    KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
    KeyEvent.KEYCODE_BUTTON_SELECT -> "SELECT"
    KeyEvent.KEYCODE_BUTTON_START -> "START"
    KeyEvent.KEYCODE_BUTTON_MODE -> "GUÍA"
    KeyEvent.KEYCODE_DPAD_UP -> "CRUCETA ↑"
    KeyEvent.KEYCODE_DPAD_DOWN -> "CRUCETA ↓"
    KeyEvent.KEYCODE_DPAD_LEFT -> "CRUCETA ←"
    KeyEvent.KEYCODE_DPAD_RIGHT -> "CRUCETA →"
    else -> KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_").removePrefix("BUTTON_")
}

/** An analog axis ("+6"), as opposed to a button or a hat direction. */
internal fun isAxisBinding(binding: String): Boolean = binding.startsWith('+') || binding.startsWith('-')

/** The key code of a button binding; null for hat directions and axes. */
internal fun buttonCode(binding: String): Int? = if (isAxisBinding(binding)) null else binding.toIntOrNull()

/** Name of a binding: a key code, a D-pad hat direction or a trigger axis. */
internal fun bindingName(binding: String): String = buttonCode(binding)?.let(::buttonName) ?: when (binding) {
    "h0up" -> "CRUCETA ↑"
    "h0down" -> "CRUCETA ↓"
    "h0left" -> "CRUCETA ←"
    "h0right" -> "CRUCETA →"
    "+6", "+8" -> "GATILLO IZQ."
    "+7", "+9" -> "GATILLO DER."
    "-1" -> "STICK IZQ. ↑"
    "+1" -> "STICK IZQ. ↓"
    "-0" -> "STICK IZQ. ←"
    "+0" -> "STICK IZQ. →"
    "-3" -> "STICK DER. ↑"
    "+3" -> "STICK DER. ↓"
    "-2" -> "STICK DER. ←"
    "+2" -> "STICK DER. →"
    else -> if (isAxisBinding(binding)) "EJE $binding" else binding.uppercase()
}

/** The same axis pushed the other way: "-1" for "+1". */
internal fun oppositeAxis(binding: String): String =
    if (binding.startsWith('-')) "+" + binding.drop(1) else "-" + binding.drop(1)

/** The drawn input that lights up for a binding in the test, as most controllers report them. */
internal fun defaultInput(binding: String): PadInput? = when (binding) {
    "h0up", KeyEvent.KEYCODE_DPAD_UP.toString() -> PadInput.UP
    "h0down", KeyEvent.KEYCODE_DPAD_DOWN.toString() -> PadInput.DOWN
    "h0left", KeyEvent.KEYCODE_DPAD_LEFT.toString() -> PadInput.LEFT
    "h0right", KeyEvent.KEYCODE_DPAD_RIGHT.toString() -> PadInput.RIGHT
    KeyEvent.KEYCODE_BUTTON_A.toString() -> PadInput.SOUTH
    KeyEvent.KEYCODE_BUTTON_B.toString() -> PadInput.EAST
    KeyEvent.KEYCODE_BUTTON_X.toString() -> PadInput.WEST
    KeyEvent.KEYCODE_BUTTON_Y.toString() -> PadInput.NORTH
    KeyEvent.KEYCODE_BUTTON_L1.toString() -> PadInput.L1
    KeyEvent.KEYCODE_BUTTON_R1.toString() -> PadInput.R1
    KeyEvent.KEYCODE_BUTTON_L2.toString(), "+6", "+8" -> PadInput.L2
    KeyEvent.KEYCODE_BUTTON_R2.toString(), "+7", "+9" -> PadInput.R2
    KeyEvent.KEYCODE_BUTTON_THUMBL.toString() -> PadInput.L3
    KeyEvent.KEYCODE_BUTTON_THUMBR.toString() -> PadInput.R3
    "-0", "+0", "-1", "+1" -> PadInput.LS_UP
    "-2", "+2", "-3", "+3" -> PadInput.RS_UP
    KeyEvent.KEYCODE_BUTTON_SELECT.toString() -> PadInput.SELECT
    KeyEvent.KEYCODE_BUTTON_START.toString() -> PadInput.START
    KeyEvent.KEYCODE_BUTTON_MODE.toString() -> PadInput.HOTKEY
    else -> null
}
