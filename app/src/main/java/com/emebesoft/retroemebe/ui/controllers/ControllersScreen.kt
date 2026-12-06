@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.emebesoft.retroemebe.ui.controllers

import com.emebesoft.retroemebe.BuildConfig
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.data.retroarch.MenuCombo
import com.emebesoft.retroemebe.ui.components.asString
import com.emebesoft.retroemebe.data.retroarch.RetroPadButton

private val panelColor = Color(0xFF141C2B)
private val lineColor = Color(0xFF2A3550)
private val idleColor = Color(0xFF2A3550)
private val doneColor = Color(0xFF4B6A9B)
private val bodyColor = Color(0xFF1B2538)

@Composable
internal fun ControllersScreen(state: ControllersState, onIntent: (ControllersIntent) -> Unit) {
    BackHandler { onIntent(ControllersIntent.Back) }
    ListenToGamepad(state.listening) { onIntent(ControllersIntent.Pad(it)) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFF192338), Color(0xFF090D16)))),
        contentAlignment = Alignment.Center,
    ) {
        when (state.step) {
            ControllersStep.Home -> HomeStep(state, onIntent)
            ControllersStep.Wizard -> WizardStep(state, onIntent)
            ControllersStep.Test -> TestStep(state)
            ControllersStep.Capture -> CaptureStep(state, onIntent)
            ControllersStep.Combo -> ComboStep(state, onIntent)
            ControllersStep.Systems -> SystemsStep(state, onIntent)
            ControllersStep.Remap -> RemapStep(state, onIntent)
        }
    }
}

// ---------------------------------------------------------------- Building blocks

@Composable
private fun rememberInitialFocus(key: Any? = Unit): FocusRequester {
    val focus = remember { FocusRequester() }
    LaunchedEffect(key) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    return focus
}

/** Centred menu with a title bar, in the style of classic frontends. */
@Composable
private fun MenuPanel(
    title: String,
    modifier: Modifier = Modifier.width(820.dp).fillMaxHeight(0.92f),
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .background(panelColor, RoundedCornerShape(16.dp))
            .border(1.dp, lineColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 24.dp, vertical = 18.dp),
    ) {
        PanelTitle(title)
        LazyColumn(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            content()
        }
        footer?.let {
            Spacer(Modifier.height(10.dp))
            it()
        }
    }
}

@Composable
private fun PanelTitle(title: String) {
    Text(
        title.uppercase(),
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 24.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 2.sp,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)))
    Spacer(Modifier.height(8.dp))
}

/** One line of a menu: name on the left, current value on the right. */
@Composable
private fun MenuRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    opens: Boolean = false,
    dimmed: Boolean = false,
    accent: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        shape = ButtonDefaults.shape(shape = RoundedCornerShape(6.dp)),
        colors = ButtonDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = if (dimmed) scheme.onSurface.copy(alpha = 0.45f) else scheme.onSurface,
            focusedContainerColor = scheme.primary,
            focusedContentColor = scheme.onPrimary,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            label.uppercase(),
            modifier = Modifier.weight(1f),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        value?.let {
            Text(
                it.uppercase(),
                color = if (accent && !focused) scheme.primary else Color.Unspecified,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (opens) Text("  ›", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MenuSection(text: String) {
    Text(
        text.uppercase(),
        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
}

@Composable
private fun Feedback(state: ControllersState) {
    val colors = MaterialTheme.colorScheme
    state.message?.let { Text(it.asString(), color = colors.primary, fontSize = 14.sp) }
    state.error?.let { Text(it.asString(), color = colors.error, fontSize = 14.sp) }
}

@Composable
private fun describe(value: Int?): String =
    if (value != null) buttonName(value) else stringResource(R.string.controllers_value_retroarch)

/** A device name, or a generic one when the controller gives none. */
@Composable
private fun deviceLabel(name: String): String = name.ifEmpty { stringResource(R.string.controllers_unknown_device) }

// ---------------------------------------------------------------- Home

@Composable
private fun HomeStep(state: ControllersState, onIntent: (ControllersIntent) -> Unit) {
    val focus = rememberInitialFocus()
    MenuPanel(
        stringResource(R.string.controllers_title),
        footer = {
            Feedback(state)
            if (state.hotkeyClash) {
                Text(
                    stringResource(R.string.controllers_hotkey_clash),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                )
            }
            val connected = if (state.controllers.isEmpty()) stringResource(R.string.controllers_none_connected)
            else stringResource(R.string.controllers_connected, state.controllers.joinToString { it.name })
            if (!BuildConfig.RETROARCH_CONFIG) {
                Hint(stringResource(R.string.controllers_hint_no_retroarch_config, connected))
                return@MenuPanel
            }
            val where = when {
                state.configPaths.isNotEmpty() -> stringResource(R.string.controllers_saved_in, state.configPaths.joinToString())
                state.busy -> stringResource(R.string.controllers_searching_config)
                else -> stringResource(R.string.controllers_config_not_found)
            }
            Hint(stringResource(R.string.controllers_hint_home, connected, where))
        },
    ) {
        if (!BuildConfig.RETROARCH_CONFIG) {
            // This version does not touch RetroArch's settings: only the controller test.
            item { MenuRow(stringResource(R.string.controllers_test), { onIntent(ControllersIntent.StartTest) }, Modifier.focusRequester(focus), opens = true) }
            return@MenuPanel
        }
        item {
            MenuRow(stringResource(R.string.controllers_setup), { onIntent(ControllersIntent.StartWizard) }, Modifier.focusRequester(focus), opens = true)
        }
        item { MenuRow(stringResource(R.string.controllers_test), { onIntent(ControllersIntent.StartTest) }, opens = true) }
        item { MenuSection(stringResource(R.string.controllers_section_shortcuts)) }
        item {
            MenuRow(
                stringResource(R.string.controllers_open_menu),
                { onIntent(ControllersIntent.ChooseCombo) },
                value = stringResource(state.config.menuCombo.label),
            )
        }
        item {
            MenuRow(
                stringResource(ControlTarget.HOTKEY.title),
                { onIntent(ControllersIntent.Capture(ControlTarget.HOTKEY)) },
                value = state.config.hotkey.let { if (it != null) buttonName(it) else stringResource(R.string.common_none) },
                accent = state.config.hotkey != null,
            )
        }
        items(listOf(ControlTarget.EXIT, ControlTarget.SAVE, ControlTarget.LOAD)) { target ->
            val value = state.value(target)
            MenuRow(
                stringResource(target.title),
                { onIntent(ControllersIntent.Capture(target)) },
                value = when {
                    state.config.hotkey == null -> stringResource(R.string.controllers_needs_hotkey)
                    value == null -> stringResource(R.string.controllers_unassigned)
                    else -> stringResource(R.string.controllers_hotkey_plus, buttonName(value))
                },
                dimmed = state.config.hotkey == null,
                accent = state.config.hotkey != null && value != null,
            )
        }
        item { MenuSection(stringResource(R.string.controllers_section_games)) }
        item {
            MenuRow(
                stringResource(R.string.controllers_coin_arcade),
                { onIntent(ControllersIntent.Capture(ControlTarget.COIN)) },
                value = describe(state.config.coin),
                accent = state.config.coin != null,
            )
        }
        item { MenuRow(stringResource(R.string.controllers_per_system), { onIntent(ControllersIntent.OpenSystems) }, opens = true) }
    }
}

// ---------------------------------------------------------------- Controller drawing

/**
 * A generic controller. [current] is drawn in the accent colour, [lit] brighter than the rest
 * (assigned in the set-up, held down in the test).
 */
@Composable
private fun PadDrawing(current: Set<PadInput>, lit: Set<PadInput>, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(modifier.aspectRatio(1.6f)) {
        fun color(vararg inputs: PadInput) = when {
            inputs.any { it in current } -> accent
            inputs.any { it in lit } -> doneColor
            else -> idleColor
        }
        val w = size.width
        val h = size.height
        // Triggers and shoulder buttons.
        drawRoundRect(color(PadInput.L2), Offset(w * 0.14f, h * 0.02f), Size(w * 0.16f, h * 0.09f), CornerRadius(h * 0.03f))
        drawRoundRect(color(PadInput.R2), Offset(w * 0.70f, h * 0.02f), Size(w * 0.16f, h * 0.09f), CornerRadius(h * 0.03f))
        drawRoundRect(color(PadInput.L1), Offset(w * 0.10f, h * 0.13f), Size(w * 0.24f, h * 0.08f), CornerRadius(h * 0.04f))
        drawRoundRect(color(PadInput.R1), Offset(w * 0.66f, h * 0.13f), Size(w * 0.24f, h * 0.08f), CornerRadius(h * 0.04f))
        // Body.
        drawRoundRect(bodyColor, Offset(w * 0.04f, h * 0.20f), Size(w * 0.92f, h * 0.70f), CornerRadius(h * 0.30f))
        drawRoundRect(
            lineColor, Offset(w * 0.04f, h * 0.20f), Size(w * 0.92f, h * 0.70f), CornerRadius(h * 0.30f),
            style = Stroke(width = 2.dp.toPx()),
        )
        // D-pad: one arm per direction.
        val dx = w * 0.24f
        val dy = h * 0.46f
        val arm = h * 0.085f
        val thick = h * 0.085f
        drawRect(color(PadInput.UP), Offset(dx - thick / 2, dy - thick / 2 - arm), Size(thick, arm))
        drawRect(color(PadInput.DOWN), Offset(dx - thick / 2, dy + thick / 2), Size(thick, arm))
        drawRect(color(PadInput.LEFT), Offset(dx - thick / 2 - arm, dy - thick / 2), Size(arm, thick))
        drawRect(color(PadInput.RIGHT), Offset(dx + thick / 2, dy - thick / 2), Size(arm, thick))
        drawRect(idleColor, Offset(dx - thick / 2, dy - thick / 2), Size(thick, thick))
        // Face buttons in a diamond.
        val fx = w * 0.76f
        val fy = h * 0.46f
        val gap = h * 0.11f
        val radius = h * 0.055f
        drawCircle(color(PadInput.NORTH), radius, Offset(fx, fy - gap))
        drawCircle(color(PadInput.SOUTH), radius, Offset(fx, fy + gap))
        drawCircle(color(PadInput.WEST), radius, Offset(fx - gap, fy))
        drawCircle(color(PadInput.EAST), radius, Offset(fx + gap, fy))
        // Select, hotkey, start.
        drawRoundRect(color(PadInput.SELECT), Offset(w * 0.39f, h * 0.43f), Size(w * 0.07f, h * 0.05f), CornerRadius(h * 0.025f))
        drawRoundRect(color(PadInput.START), Offset(w * 0.54f, h * 0.43f), Size(w * 0.07f, h * 0.05f), CornerRadius(h * 0.025f))
        drawCircle(color(PadInput.HOTKEY), h * 0.045f, Offset(w * 0.5f, h * 0.31f))
        // Sticks (pressed in as L3 and R3).
        // The left stick lights for L3 and its directions alike; the arrow shows a direction asked.
        stick(color(PadInput.L3, PadInput.LS_UP, PadInput.LS_LEFT), Offset(w * 0.37f, h * 0.70f), h * 0.085f)
        stick(color(PadInput.R3, PadInput.RS_UP, PadInput.RS_LEFT), Offset(w * 0.63f, h * 0.70f), h * 0.085f)
        val arrow = h * 0.16f
        when {
            PadInput.LS_UP in current -> drawLine(accent, Offset(w * 0.37f, h * 0.70f), Offset(w * 0.37f, h * 0.70f - arrow), 4.dp.toPx())
            PadInput.LS_LEFT in current -> drawLine(accent, Offset(w * 0.37f, h * 0.70f), Offset(w * 0.37f - arrow, h * 0.70f), 4.dp.toPx())
            PadInput.RS_UP in current -> drawLine(accent, Offset(w * 0.63f, h * 0.70f), Offset(w * 0.63f, h * 0.70f - arrow), 4.dp.toPx())
            PadInput.RS_LEFT in current -> drawLine(accent, Offset(w * 0.63f, h * 0.70f), Offset(w * 0.63f - arrow, h * 0.70f), 4.dp.toPx())
        }
    }
}

private fun DrawScope.stick(color: Color, center: Offset, radius: Float) {
    drawCircle(Color(0xFF101725), radius * 1.25f, center)
    drawCircle(color, radius, center)
}

// ---------------------------------------------------------------- Set-up

@Composable
private fun WizardStep(state: ControllersState, onIntent: (ControllersIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    LaunchedEffect(state.wizardIndex) {
        if (state.wizardDevice != null) listState.animateScrollToItem((state.wizardIndex - 3).coerceAtLeast(0))
    }
    Column(
        modifier = Modifier
            .width(1040.dp)
            .fillMaxHeight(0.92f)
            .background(panelColor, RoundedCornerShape(16.dp))
            .border(1.dp, lineColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 28.dp, vertical = 18.dp),
    ) {
        PanelTitle(stringResource(R.string.controllers_setup))
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(
                modifier = Modifier.weight(0.5f).fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val current = setOfNotNull(state.wizardInput)
                PadDrawing(current, state.wizardBindings.keys, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                val prompt = when {
                    state.wizardDevice == null -> stringResource(R.string.controllers_wizard_press_any)
                    state.wizardDone -> stringResource(R.string.controllers_wizard_done)
                    else -> stringResource(R.string.controllers_wizard_press, state.wizardInput?.let { stringResource(it.label) }.orEmpty())
                }
                Text(
                    prompt.uppercase(),
                    color = if (state.wizardDone) colors.primary else colors.onBackground,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
                state.wizardDevice?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(deviceLabel(it), color = colors.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
                state.error?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it.asString(), color = colors.error, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
            Column(modifier = Modifier.weight(0.5f).fillMaxHeight()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(PadInput.entries) { index, input ->
                        WizardLine(
                            input = input,
                            binding = state.wizardBindings[input],
                            current = state.wizardDevice != null && index == state.wizardIndex,
                            asked = state.wizardDevice != null && index < state.wizardIndex,
                        )
                    }
                }
                if (state.wizardDone) {
                    val focus = rememberInitialFocus(state.wizardDone)
                    Spacer(Modifier.height(8.dp))
                    MenuRow(stringResource(R.string.common_save), { onIntent(ControllersIntent.SaveWizard) }, Modifier.focusRequester(focus), accent = true)
                    MenuRow(stringResource(R.string.controllers_wizard_restart), { onIntent(ControllersIntent.StartWizard) })
                    MenuRow(stringResource(R.string.common_cancel), { onIntent(ControllersIntent.Back) })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Hint(stringResource(R.string.controllers_wizard_hint))
    }
}

@Composable
private fun WizardLine(input: PadInput, binding: String?, current: Boolean, asked: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (current) colors.primary.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(6.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            (if (current) "▶  " else "") + stringResource(input.label).uppercase(),
            modifier = Modifier.weight(1f),
            color = if (current) colors.primary else colors.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            when {
                binding != null -> bindingName(binding)
                asked -> stringResource(R.string.controllers_wizard_skipped)
                else -> ""
            },
            color = if (binding != null) colors.primary else colors.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
        )
    }
}

// ---------------------------------------------------------------- Test

@Composable
private fun TestStep(state: ControllersState) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(1040.dp)
            .fillMaxHeight(0.92f)
            .background(panelColor, RoundedCornerShape(16.dp))
            .border(1.dp, lineColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 28.dp, vertical = 18.dp),
    ) {
        PanelTitle(stringResource(R.string.controllers_test))
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(
                modifier = Modifier.weight(0.5f).fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
            ) {
                PadDrawing(emptySet(), state.pressed.mapNotNull(::defaultInput).toSet(), Modifier.fillMaxWidth())
            }
            Column(modifier = Modifier.weight(0.5f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MenuSection(stringResource(R.string.controllers_section_connected))
                if (state.controllers.isEmpty()) Text(stringResource(R.string.common_none), color = colors.error)
                state.controllers.forEach { controller ->
                    Text(
                        "${controller.name}  ·  %04X:%04X".format(controller.vendorId, controller.productId),
                        color = colors.onBackground,
                        fontSize = 14.sp,
                    )
                }
                MenuSection(stringResource(R.string.controllers_section_last_buttons))
                if (state.history.isEmpty()) Text(stringResource(R.string.controllers_test_press_any), color = colors.onSurfaceVariant)
                state.history.forEach { key ->
                    Row {
                        Text(bindingName(key.binding), modifier = Modifier.width(130.dp), color = colors.primary, fontWeight = FontWeight.Bold)
                        Text(
                            "${key.binding}  ·  ${deviceLabel(key.device)}",
                            color = colors.onSurfaceVariant,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Hint(stringResource(R.string.controllers_test_hint))
    }
}

// ---------------------------------------------------------------- One button

@Composable
private fun CaptureStep(state: ControllersState, onIntent: (ControllersIntent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val target = state.capturing ?: return
    val focus = rememberInitialFocus(target)
    MenuPanel(
        stringResource(target.title),
        modifier = Modifier.width(640.dp),
        footer = {
            Hint(stringResource(R.string.controllers_capture_hint))
        },
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.controllers_capture_press), color = colors.primary, fontSize = 22.sp, fontWeight = FontWeight.Black)
                if (target.needsHotkey) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.controllers_capture_with_hotkey, describe(state.config.hotkey)),
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.controllers_capture_current, describe(state.value(target))), color = colors.onSurfaceVariant, fontSize = 14.sp)
                state.error?.let { Text(it.asString(), color = colors.error, fontSize = 14.sp) }
            }
        }
        item { MenuRow(stringResource(R.string.common_cancel), { onIntent(ControllersIntent.Back) }, Modifier.focusRequester(focus)) }
        item { MenuRow(stringResource(R.string.controllers_remove), { onIntent(ControllersIntent.Clear(target)) }) }
    }
}

// ---------------------------------------------------------------- Menu combo

@Composable
private fun ComboStep(state: ControllersState, onIntent: (ControllersIntent) -> Unit) {
    val focus = rememberInitialFocus()
    MenuPanel(
        stringResource(R.string.controllers_open_menu),
        modifier = Modifier.width(720.dp),
        footer = { Hint(stringResource(R.string.controllers_combo_hint)) },
    ) {
        items(MenuCombo.entries) { combo ->
            val current = combo == state.config.menuCombo
            MenuRow(
                stringResource(combo.label),
                { onIntent(ControllersIntent.SetCombo(combo)) },
                if (current) Modifier.focusRequester(focus) else Modifier,
                value = if (current) "✓" else null,
                accent = true,
            )
        }
    }
}

// ---------------------------------------------------------------- Per system

@Composable
private fun SystemsStep(state: ControllersState, onIntent: (ControllersIntent) -> Unit) {
    val focus = rememberInitialFocus()
    MenuPanel(
        stringResource(R.string.controllers_per_system),
        footer = { Hint(stringResource(R.string.controllers_systems_hint)) },
    ) {
        if (state.systems.isEmpty()) {
            item {
                MenuRow(stringResource(R.string.controllers_no_systems), { onIntent(ControllersIntent.Back) }, Modifier.focusRequester(focus))
            }
        }
        itemsIndexed(state.systems, key = { _, system -> system.id }) { index, system ->
            MenuRow(
                system.name,
                { onIntent(ControllersIntent.OpenRemap(system.id)) },
                if (index == 0) Modifier.focusRequester(focus) else Modifier,
                opens = true,
            )
        }
    }
}

@Composable
private fun RemapStep(state: ControllersState, onIntent: (ControllersIntent) -> Unit) {
    val system = state.remapSystem ?: return
    val focus = rememberInitialFocus(system.id)
    MenuPanel(
        stringResource(R.string.controllers_remap_title, system.name),
        footer = {
            Feedback(state)
            Hint(stringResource(R.string.controllers_remap_hint, state.remapCore ?: "…"))
        },
    ) {
        item { MenuRow(stringResource(R.string.controllers_swap_ab), { onIntent(ControllersIntent.SwapAB) }, Modifier.focusRequester(focus)) }
        item { MenuRow(stringResource(R.string.controllers_swap_xy), { onIntent(ControllersIntent.SwapXY) }) }
        item { MenuSection(stringResource(R.string.controllers_section_buttons)) }
        items(RetroPadButton.entries) { button ->
            val target = state.target(button)
            MenuRow(
                stringResource(button.label),
                { onIntent(ControllersIntent.CycleButton(button)) },
                value = stringResource(target.label),
                accent = target != button,
            )
        }
        item { MenuSection(stringResource(R.string.common_save)) }
        item { MenuRow(stringResource(R.string.controllers_reset), { onIntent(ControllersIntent.ResetRemap) }) }
        item {
            MenuRow(
                stringResource(if (state.busy) R.string.common_saving else R.string.common_save),
                { if (!state.busy) onIntent(ControllersIntent.SaveRemap) },
                accent = true,
            )
        }
    }
}
