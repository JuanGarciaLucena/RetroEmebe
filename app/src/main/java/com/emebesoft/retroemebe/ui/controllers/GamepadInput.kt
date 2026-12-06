package com.emebesoft.retroemebe.ui.controllers

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/**
 * A button of a controller, pressed or released. [binding] is written the way RetroArch for
 * Android binds it: the Android key code ("96"), a direction of the D-pad hat ("h0up"), or an
 * analog axis pushed past half way ("+6"), as triggers are.
 */
internal data class PadEvent(val binding: String, val pressed: Boolean, val device: String)

/**
 * Takes the controller's input straight from the activity while a screen listens, before the
 * focus system sees it: so buttons do not move the focus, and the D-pad of controllers that
 * report it as a hat (like Xbox ones) can be read too. The remote's keys always pass through.
 */
internal object GamepadInput {
    private var listener: ((PadEvent) -> Unit)? = null
    /** Hat direction held on each device, horizontal and vertical. */
    private val hats = mutableMapOf<Int, Pair<String?, String?>>()
    /** Trigger and stick axes held past their threshold on each device. */
    private val axes = mutableMapOf<Int, Set<String>>()

    /**
     * Analog triggers, with the number RetroArch for Android gives each axis. Xbox controllers
     * report theirs as BRAKE/GAS, others as LTRIGGER/RTRIGGER; some send both.
     */
    private val triggerAxes = listOf(
        MotionEvent.AXIS_LTRIGGER to 6,
        MotionEvent.AXIS_RTRIGGER to 7,
        MotionEvent.AXIS_BRAKE to 8,
        MotionEvent.AXIS_GAS to 9,
    )

    /** Analog sticks, both directions: left stick X/Y, right stick Z/RZ (0 to 3 in RetroArch). */
    private val stickAxes = listOf(
        MotionEvent.AXIS_X to 0,
        MotionEvent.AXIS_Y to 1,
        MotionEvent.AXIS_Z to 2,
        MotionEvent.AXIS_RZ to 3,
    )

    fun onKey(event: KeyEvent): Boolean {
        val listener = listener ?: return false
        if (!isControllerKey(event)) return false
        val device = deviceName(event.device)
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) listener(PadEvent(event.keyCode.toString(), true, device))
            KeyEvent.ACTION_UP -> listener(PadEvent(event.keyCode.toString(), false, device))
        }
        return true
    }

    fun onMotion(event: MotionEvent): Boolean {
        val listener = listener ?: return false
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.action != MotionEvent.ACTION_MOVE) return false
        val x = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val y = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val newX = when {
            x < -0.5f -> "h0left"
            x > 0.5f -> "h0right"
            else -> null
        }
        val newY = when {
            y < -0.5f -> "h0up"
            y > 0.5f -> "h0down"
            else -> null
        }
        val (oldX, oldY) = hats[event.deviceId] ?: (null to null)
        val device = deviceName(event.device)
        if (oldX != newX) {
            oldX?.let { listener(PadEvent(it, false, device)) }
            newX?.let { listener(PadEvent(it, true, device)) }
        }
        if (oldY != newY) {
            oldY?.let { listener(PadEvent(it, false, device)) }
            newY?.let { listener(PadEvent(it, true, device)) }
        }
        hats[event.deviceId] = newX to newY

        val held = mutableSetOf<String>()
        for ((axis, index) in triggerAxes) if (event.getAxisValue(axis) > 0.5f) held += "+$index"
        for ((axis, index) in stickAxes) {
            val value = event.getAxisValue(axis)
            if (value > 0.6f) held += "+$index"
            if (value < -0.6f) held += "-$index"
        }
        val before = axes[event.deviceId].orEmpty()
        (before - held).forEach { listener(PadEvent(it, false, device)) }
        (held - before).forEach { listener(PadEvent(it, true, device)) }
        axes[event.deviceId] = held
        // Sticks are taken too, so they do not move the focus while listening.
        return true
    }

    fun start(onEvent: (PadEvent) -> Unit) {
        hats.clear()
        axes.clear()
        listener = onEvent
    }

    fun stop() {
        listener = null
        hats.clear()
        axes.clear()
    }

    /** Gamepad buttons, and D-pad keys only when they come from a controller (not the remote). */
    private fun isControllerKey(event: KeyEvent): Boolean {
        if (KeyEvent.isGamepadButton(event.keyCode)) return true
        val dpad = event.keyCode in setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        )
        return dpad && (event.isFromSource(InputDevice.SOURCE_GAMEPAD) || event.isFromSource(InputDevice.SOURCE_JOYSTICK))
    }

    /** The controller's own name; empty when Android gives none (the screen shows a generic name). */
    private fun deviceName(device: InputDevice?): String = device?.name.orEmpty()
}

/** While [enabled], every controller button goes to [onEvent] instead of the screen. */
@Composable
internal fun ListenToGamepad(enabled: Boolean, onEvent: (PadEvent) -> Unit) {
    val current by rememberUpdatedState(onEvent)
    DisposableEffect(enabled) {
        if (enabled) GamepadInput.start { current(it) }
        onDispose { if (enabled) GamepadInput.stop() }
    }
}
