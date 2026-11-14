package com.emebesoft.retroemebe.ui.controllers

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.emebesoft.retroemebe.GameSystem
import com.emebesoft.retroemebe.RetroEmebeApp
import com.emebesoft.retroemebe.data.ControlsConfig
import com.emebesoft.retroemebe.data.RetroArchControls
import com.emebesoft.retroemebe.data.RetroArchCores
import com.emebesoft.retroemebe.data.RetroPadButton
import com.emebesoft.retroemebe.data.SystemRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ControllersViewModel(
    private val controls: RetroArchControls,
    private val systems: SystemRepository,
    private val cores: RetroArchCores,
) : ViewModel() {
    private val _state = MutableStateFlow(ControllersState())
    val state: StateFlow<ControllersState> = _state.asStateFlow()

    private val _effects = Channel<ControllersEffect>(Channel.BUFFERED)
    val effects: Flow<ControllersEffect> = _effects.receiveAsFlow()

    /** When each binding held down was pressed, to tell a tap from a long press. */
    private val downTimes = mutableMapOf<String, Long>()

    fun onIntent(intent: ControllersIntent) {
        when (intent) {
            ControllersIntent.Open -> open()
            ControllersIntent.Back -> back()
            ControllersIntent.StartTest -> {
                downTimes.clear()
                _state.update {
                    it.copy(step = ControllersStep.Test, pressed = emptySet(), history = emptyList(), controllers = connectedControllers())
                }
            }
            is ControllersIntent.Pad -> if (intent.event.pressed) padDown(intent.event) else padUp(intent.event)
            ControllersIntent.StartWizard -> {
                downTimes.clear()
                _state.update {
                    it.copy(
                        step = ControllersStep.Wizard,
                        wizardDevice = null,
                        wizardIndex = 0,
                        wizardBindings = emptyMap(),
                        pressed = emptySet(),
                        message = null,
                        error = null,
                    )
                }
            }
            ControllersIntent.SaveWizard -> saveWizard()
            is ControllersIntent.Capture -> capture(intent.target)
            is ControllersIntent.Clear -> {
                saveConfig(_state.value.config.with(intent.target, null))
                _state.update { it.copy(step = ControllersStep.Home, capturing = null) }
            }
            ControllersIntent.ChooseCombo -> _state.update { it.copy(step = ControllersStep.Combo, message = null, error = null) }
            is ControllersIntent.SetCombo -> {
                saveConfig(_state.value.config.copy(menuCombo = intent.combo))
                _state.update { it.copy(step = ControllersStep.Home) }
            }
            ControllersIntent.OpenSystems -> _state.update {
                it.copy(step = ControllersStep.Systems, systems = systems.systems.value, message = null, error = null)
            }
            is ControllersIntent.OpenRemap -> openRemap(intent.systemId)
            is ControllersIntent.CycleButton -> _state.update { state ->
                val entries = RetroPadButton.entries
                val next = entries[(state.target(intent.button).ordinal + 1) % entries.size]
                state.copy(remap = state.remap.with(intent.button, next), message = null, error = null)
            }
            ControllersIntent.SwapAB -> swap(RetroPadButton.A, RetroPadButton.B)
            ControllersIntent.SwapXY -> swap(RetroPadButton.X, RetroPadButton.Y)
            ControllersIntent.ResetRemap -> _state.update { it.copy(remap = emptyMap(), message = null, error = null) }
            ControllersIntent.SaveRemap -> saveRemap()
        }
    }

    private fun open() {
        _state.update {
            ControllersState(config = controls.config(), controllers = connectedControllers(), busy = true)
        }
        viewModelScope.launch {
            val paths = withContext(Dispatchers.IO) { runCatching { controls.configFiles().map { it.path } }.getOrDefault(emptyList()) }
            _state.update { it.copy(configPaths = paths, busy = false) }
        }
    }

    private fun back() {
        val step = _state.value.step
        when (step) {
            ControllersStep.Home -> _effects.trySend(ControllersEffect.Closed)
            ControllersStep.Remap -> _state.update { it.copy(step = ControllersStep.Systems, message = null, error = null) }
            else -> {
                downTimes.clear()
                _state.update { it.copy(step = ControllersStep.Home, capturing = null, pressed = emptySet()) }
            }
        }
    }

    private fun padDown(event: PadEvent) {
        downTimes[event.binding] = SystemClock.uptimeMillis()
        _state.update { state ->
            val history = if (state.step == ControllersStep.Test) {
                (listOf(PressedKey(event.binding, event.device)) + state.history).take(8)
            } else state.history
            state.copy(pressed = state.pressed + event.binding, history = history)
        }
    }

    /** Buttons count when released, so the press that opened the screen is never taken. */
    private fun padUp(event: PadEvent) {
        val downAt = downTimes.remove(event.binding) ?: return
        val held = SystemClock.uptimeMillis() - downAt >= HOLD_MS
        _state.update { it.copy(pressed = it.pressed - event.binding) }
        val state = _state.value
        when (state.step) {
            ControllersStep.Test -> if (held && event.binding == KeyEvent.KEYCODE_BUTTON_B.toString()) back()
            ControllersStep.Capture -> {
                val target = state.capturing ?: return
                if (held && event.binding == KeyEvent.KEYCODE_BUTTON_B.toString()) {
                    back()
                    return
                }
                val code = buttonCode(event.binding)
                if (code == null) {
                    _state.update { it.copy(error = "La cruceta y los gatillos analógicos no sirven aquí: elige un botón.") }
                    return
                }
                saveConfig(state.config.with(target, code))
                _state.update { it.copy(step = ControllersStep.Home, capturing = null, pressed = emptySet()) }
            }
            ControllersStep.Wizard -> wizardInput(state, event, held)
            else -> Unit
        }
    }

    /**
     * The set-up: the first button names the controller; then each button is taken for the input
     * on screen, and holding any button for a moment skips that input.
     */
    private fun wizardInput(state: ControllersState, event: PadEvent, held: Boolean) {
        if (state.wizardDevice == null) {
            _state.update { it.copy(wizardDevice = event.device, wizardIndex = 0) }
            return
        }
        val input = state.wizardInput ?: return
        var error: String? = null
        val bindings = when {
            held -> state.wizardBindings - input
            input.stick != null && !isAxisBinding(event.binding) -> {
                // A button pressed while a stick is asked: ask again rather than bind it.
                _state.update { it.copy(error = "Mueve el stick (o mantén un botón para saltarlo).", pressed = emptySet()) }
                return
            }
            input == PadInput.HOTKEY && buttonCode(event.binding) == null -> {
                error = "La cruceta o un gatillo analógico no pueden ser el botón de atajos; se ha saltado."
                state.wizardBindings - input
            }
            else -> state.wizardBindings + (input to event.binding)
        }
        _state.update {
            it.copy(wizardBindings = bindings, wizardIndex = it.wizardIndex + 1, error = error, pressed = emptySet())
        }
    }

    /** Writes the set-up as player 1's buttons; inputs skipped fall back to RetroArch's own profile. */
    private fun saveWizard() {
        val state = _state.value
        // Each input is either a button (or hat) or an axis: the other key is cleared so they do not mix.
        val bindings = mutableMapOf<String, String>()
        for (input in PadInput.entries) {
            input.stickKeys?.let { (minusKey, plusKey) ->
                val binding = state.wizardBindings[input]
                bindings[minusKey] = binding ?: "nul"
                bindings[plusKey] = binding?.let(::oppositeAxis) ?: "nul"
            }
            val buttonKey = input.configKey ?: continue
            val axisKey = input.axisKey ?: continue
            val binding = state.wizardBindings[input]
            val axis = binding != null && isAxisBinding(binding)
            bindings[buttonKey] = if (binding != null && !axis) binding else "nul"
            bindings[axisKey] = if (binding != null && axis) binding else "nul"
        }
        val hotkey = state.wizardBindings[PadInput.HOTKEY]?.let(::buttonCode) ?: state.config.hotkey
        _state.update { it.copy(step = ControllersStep.Home, busy = true) }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { controls.saveBindings(bindings) }
            saveConfig(state.config.copy(hotkey = hotkey))
        }
    }

    private fun capture(target: ControlTarget) {
        val state = _state.value
        if (target.needsHotkey && state.config.hotkey == null) {
            _state.update { it.copy(error = "Primero elige el botón de atajos: «${target.title}» se hace manteniéndolo pulsado.") }
            return
        }
        downTimes.clear()
        _state.update {
            it.copy(step = ControllersStep.Capture, capturing = target, pressed = emptySet(), message = null, error = null)
        }
    }

    private fun saveConfig(config: ControlsConfig) {
        _state.update { it.copy(config = config, busy = true, message = null, error = null) }
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching { controls.saveConfig(config) }.getOrElse { it.message ?: "Error al guardar" }
            }
            _state.update {
                it.copy(busy = false, error = error, message = if (error == null) "Guardado en RetroArch." else null)
            }
        }
    }

    private fun openRemap(systemId: String) {
        val system = _state.value.systems.firstOrNull { it.id == systemId } ?: return
        _state.update {
            it.copy(
                step = ControllersStep.Remap,
                remapSystem = system,
                remapCore = null,
                remap = controls.remap(systemId),
                busy = true,
                message = null,
                error = null,
            )
        }
        viewModelScope.launch {
            val core = withContext(Dispatchers.IO) { coreFor(system) }
            _state.update { it.copy(remapCore = core, busy = false) }
        }
    }

    /** The same choice as when launching: a core typed in the editor, the detected one, the default. */
    private fun coreFor(system: GameSystem): String {
        if (systems.override(system.id)?.core != null) return system.core
        return runCatching { cores.detect(listOf(system))[system.id] }.getOrNull() ?: system.core
    }

    private fun swap(first: RetroPadButton, second: RetroPadButton) {
        _state.update { state ->
            val swapped = state.target(first) == second && state.target(second) == first
            val remap = if (swapped) state.remap.with(first, first).with(second, second)
            else state.remap.with(first, second).with(second, first)
            state.copy(remap = remap, message = null, error = null)
        }
    }

    private fun saveRemap() {
        val state = _state.value
        val system = state.remapSystem ?: return
        val core = state.remapCore ?: return
        _state.update { it.copy(busy = true, message = null, error = null) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { controls.saveRemap(system, core, state.remap) } }
            _state.update {
                it.copy(
                    busy = false,
                    message = result.getOrNull()?.let { path ->
                        if (state.remap.isEmpty()) "Sin cambios: se quitó $path" else "Guardado en $path"
                    },
                    error = result.exceptionOrNull()?.let { e -> "No se pudo guardar: ${e.message}" },
                )
            }
        }
    }

    private fun connectedControllers(): List<ControllerInfo> = InputDevice.getDeviceIds().toList()
        .mapNotNull { InputDevice.getDevice(it) }
        .filter { device ->
            !device.isVirtual && (
                device.supportsSource(InputDevice.SOURCE_GAMEPAD) || device.supportsSource(InputDevice.SOURCE_JOYSTICK)
            )
        }
        .distinctBy { it.descriptor }
        .map { ControllerInfo(it.name, it.vendorId, it.productId) }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as RetroEmebeApp
                val container = app.container
                ControllersViewModel(container.controls, container.systems, container.retroArchCores)
            }
        }
    }
}

private fun ControlsConfig.with(target: ControlTarget, value: Int?): ControlsConfig = when (target) {
    ControlTarget.COIN -> copy(coin = value)
    ControlTarget.HOTKEY -> copy(hotkey = value)
    ControlTarget.EXIT -> copy(exit = value)
    ControlTarget.SAVE -> copy(save = value)
    ControlTarget.LOAD -> copy(load = value)
}

/** Sets what [from] sends; sending itself is the default, so it is not kept. */
private fun Map<RetroPadButton, RetroPadButton>.with(from: RetroPadButton, to: RetroPadButton) =
    if (from == to) this - from else this + (from to to)
