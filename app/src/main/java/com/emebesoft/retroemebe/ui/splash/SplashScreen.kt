package com.emebesoft.retroemebe.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Navy = Color(0xFF192338)
private val White = Color(0xFFF3F5FA)
private val Lime = Color(0xFFD9FC8F)
private val Slate = Color(0xFF97A9C9)

private const val NAME = "RETROEMEBE"
private val glyphs = mapOf(
    'R' to listOf("11110", "10001", "10001", "11110", "10100", "10010", "10001"),
    'E' to listOf("11111", "10000", "10000", "11110", "10000", "10000", "11111"),
    'T' to listOf("11111", "00100", "00100", "00100", "00100", "00100", "00100"),
    'O' to listOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"),
    'M' to listOf("10001", "11011", "10101", "10101", "10001", "10001", "10001"),
    'B' to listOf("11110", "10001", "10001", "11110", "10001", "10001", "11110"),
)

/**
 * Animated start: it begins exactly like the window background (the icon, 108 dp, centred),
 * zooms in, presses the pad and the buttons, writes the name and fades out. About two seconds.
 */
@Composable
internal fun SplashScreen(onFinished: () -> Unit) {
    val zoom = remember { Animatable(1f) }
    val press = remember { Animatable(1f) }
    val buttonA = remember { Animatable(0f) }
    val buttonB = remember { Animatable(0f) }
    val shine = remember { Animatable(0f) }
    val letters = remember { Animatable(0f) }
    val visibility = remember { Animatable(1f) }
    val currentOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        zoom.animateTo(1.6f, tween(450, easing = FastOutSlowInEasing))
        press.animateTo(0.86f, tween(90))
        press.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 700f))
        coroutineScope {
            launch {
                buttonA.animateTo(1f, tween(150))
                buttonA.animateTo(0f, tween(280))
            }
            launch {
                delay(150)
                buttonB.animateTo(1f, tween(150))
                buttonB.animateTo(0f, tween(280))
            }
        }
        coroutineScope {
            launch { shine.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
            launch { letters.animateTo(NAME.length.toFloat(), tween(600, easing = LinearEasing)) }
        }
        delay(350)
        visibility.animateTo(0f, tween(300))
        currentOnFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = visibility.value }
            .background(Navy),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(108.dp)
                .graphicsLayer {
                    scaleX = zoom.value
                    scaleY = zoom.value
                },
        ) {
            val unit = size.width / 108f
            // Same placement as ic_launcher_foreground: the 120-unit design centred in the safe zone.
            withTransform({
                translate(left = 12.42f * unit, top = 8.79f * unit)
                scale(0.66f * unit, 0.66f * unit, pivot = Offset.Zero)
            }) {
                scale(press.value, pivot = Offset(41f, 60f)) {
                    drawRoundRect(White, Offset(18f, 52f), Size(46f, 16f), CornerRadius(3f, 3f))
                    drawRoundRect(White, Offset(33f, 37f), Size(16f, 46f), CornerRadius(3f, 3f))
                }
                button(Offset(98f, 50f), Lime, buttonA.value)
                button(Offset(82f, 70f), Slate, buttonB.value)
                drawRoundRect(Lime, Offset(18f, 96f), Size(84f, 4f), CornerRadius(2f, 2f))
                val progress = shine.value
                if (progress > 0f && progress < 1f) {
                    clipRect(left = 18f, top = 96f, right = 102f, bottom = 100f) {
                        val x = 18f - 16f + (84f + 16f) * progress
                        drawRect(White.copy(alpha = 0.85f), Offset(x, 96f), Size(16f, 4f))
                    }
                }
            }
        }
        Canvas(
            modifier = Modifier
                .offset(y = 92.dp)
                .size(width = 236.dp, height = 28.dp),
        ) {
            val pixel = size.width / (NAME.length * 6 - 1)
            NAME.forEachIndexed { index, letter ->
                val shown = (letters.value - index).coerceIn(0f, 1f)
                if (shown <= 0f) return@forEachIndexed
                glyphs.getValue(letter).forEachIndexed { row, bits ->
                    bits.forEachIndexed { column, bit ->
                        if (bit == '1') {
                            drawRect(
                                White.copy(alpha = shown),
                                Offset((index * 6 + column) * pixel, row * pixel),
                                Size(pixel, pixel),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A round button that lights up and grows a little while [glow] goes from 0 to 1 and back. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.button(center: Offset, color: Color, glow: Float) {
    if (glow > 0f) drawCircle(color.copy(alpha = 0.35f * glow), radius = 10f + 9f * glow, center = center)
    drawCircle(if (glow > 0.5f) Color.White else color, radius = 10f * (1f + 0.12f * glow), center = center)
}
