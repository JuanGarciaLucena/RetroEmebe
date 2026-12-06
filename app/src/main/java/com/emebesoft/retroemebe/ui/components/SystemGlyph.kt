package com.emebesoft.retroemebe.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.emebesoft.retroemebe.BuildConfig
import kotlin.math.min

/** Kinds of system, each with its own drawing. */
private enum class GlyphKind { HANDHELD, DISC, ARCADE, COMPUTER, CARTRIDGE }

private fun kindOf(systemId: String): GlyphKind = when (systemId) {
    "gb", "gbc", "gba", "nds", "gamegear", "ngp", "ngpc", "wonderswan", "wonderswancolor", "lynx", "psp" ->
        GlyphKind.HANDHELD
    "psx", "segacd", "saturn", "dreamcast", "pcenginecd" -> GlyphKind.DISC
    "mame", "fbneo", "neogeo" -> GlyphKind.ARCADE
    "msx" -> GlyphKind.COMPUTER
    else -> GlyphKind.CARTRIDGE
}

/**
 * RetroEmebe's own line drawing for a kind of system (handheld, disc, arcade, computer or
 * cartridge), with no brand or console design in it. Used where third-party pictures can't be.
 */
@Composable
internal fun SystemGlyph(systemId: String, color: Color, modifier: Modifier = Modifier) {
    val kind = kindOf(systemId)
    Canvas(modifier) {
        val side = min(size.width, size.height) * 0.82f
        val origin = Offset((size.width - side) / 2f, (size.height - side) / 2f)
        val stroke = Stroke(width = side * 0.045f)
        when (kind) {
            GlyphKind.HANDHELD -> handheld(origin, side, color, stroke)
            GlyphKind.DISC -> disc(origin, side, color, stroke)
            GlyphKind.ARCADE -> arcade(origin, side, color, stroke)
            GlyphKind.COMPUTER -> computer(origin, side, color, stroke)
            GlyphKind.CARTRIDGE -> cartridge(origin, side, color, stroke)
        }
    }
}

/** The console picture where this version may show it, otherwise RetroEmebe's own drawing. */
@Composable
internal fun SystemArt(systemId: String, glyphColor: Color, modifier: Modifier = Modifier) {
    if (BuildConfig.CONSOLE_PICTURES) SystemImage(systemId, modifier) else SystemGlyph(systemId, glyphColor, modifier)
}

private fun DrawScope.handheld(o: Offset, s: Float, color: Color, stroke: Stroke) {
    val body = Size(s * 0.58f, s * 0.92f)
    val left = o.x + (s - body.width) / 2f
    val top = o.y + s * 0.04f
    drawRoundRect(color, Offset(left, top), body, CornerRadius(s * 0.07f), style = stroke)
    drawRoundRect(color, Offset(left + s * 0.07f, top + s * 0.08f), Size(body.width - s * 0.14f, s * 0.36f), CornerRadius(s * 0.02f), style = stroke)
    // Cross pad and two buttons.
    val padX = left + s * 0.16f
    val padY = top + s * 0.62f
    val arm = s * 0.06f
    drawRect(color, Offset(padX - arm, padY - arm / 3f), Size(arm * 2f, arm * 2f / 3f))
    drawRect(color, Offset(padX - arm / 3f, padY - arm), Size(arm * 2f / 3f, arm * 2f))
    drawCircle(color, s * 0.035f, Offset(left + body.width - s * 0.12f, padY - s * 0.03f))
    drawCircle(color, s * 0.035f, Offset(left + body.width - s * 0.2f, padY + s * 0.04f))
}

private fun DrawScope.disc(o: Offset, s: Float, color: Color, stroke: Stroke) {
    val center = Offset(o.x + s / 2f, o.y + s / 2f)
    drawCircle(color, s * 0.46f, center, style = stroke)
    drawCircle(color, s * 0.11f, center, style = stroke)
    // A shine on the surface.
    drawArc(
        color, startAngle = 200f, sweepAngle = 60f, useCenter = false,
        topLeft = Offset(center.x - s * 0.3f, center.y - s * 0.3f), size = Size(s * 0.6f, s * 0.6f), style = stroke,
    )
}

private fun DrawScope.arcade(o: Offset, s: Float, color: Color, stroke: Stroke) {
    val cabinet = Path().apply {
        moveTo(o.x + s * 0.24f, o.y + s * 0.02f)
        lineTo(o.x + s * 0.76f, o.y + s * 0.02f)
        lineTo(o.x + s * 0.76f, o.y + s * 0.98f)
        lineTo(o.x + s * 0.24f, o.y + s * 0.98f)
        close()
    }
    drawPath(cabinet, color, style = stroke)
    drawRect(color, Offset(o.x + s * 0.32f, o.y + s * 0.12f), Size(s * 0.36f, s * 0.3f), style = stroke)
    // Control panel: a stick and two buttons.
    drawLine(color, Offset(o.x + s * 0.24f, o.y + s * 0.52f), Offset(o.x + s * 0.76f, o.y + s * 0.52f), stroke.width)
    drawLine(color, Offset(o.x + s * 0.38f, o.y + s * 0.6f), Offset(o.x + s * 0.38f, o.y + s * 0.68f), stroke.width)
    drawCircle(color, s * 0.035f, Offset(o.x + s * 0.38f, o.y + s * 0.58f))
    drawCircle(color, s * 0.03f, Offset(o.x + s * 0.56f, o.y + s * 0.64f))
    drawCircle(color, s * 0.03f, Offset(o.x + s * 0.66f, o.y + s * 0.62f))
}

private fun DrawScope.computer(o: Offset, s: Float, color: Color, stroke: Stroke) {
    val top = o.y + s * 0.3f
    drawRoundRect(color, Offset(o.x, top), Size(s, s * 0.42f), CornerRadius(s * 0.04f), style = stroke)
    val key = s * 0.07f
    for (row in 0 until 3) {
        for (column in 0 until 8) {
            drawRect(color, Offset(o.x + s * 0.08f + column * key * 1.5f, top + s * 0.08f + row * key * 1.3f), Size(key, key * 0.8f))
        }
    }
}

private fun DrawScope.cartridge(o: Offset, s: Float, color: Color, stroke: Stroke) {
    val left = o.x + s * 0.14f
    val width = s * 0.72f
    val shape = Path().apply {
        moveTo(left, o.y + s * 0.06f)
        lineTo(left + width, o.y + s * 0.06f)
        lineTo(left + width, o.y + s * 0.94f)
        lineTo(left + width * 0.8f, o.y + s * 0.94f)
        lineTo(left + width * 0.8f, o.y + s * 0.86f)
        lineTo(left + width * 0.2f, o.y + s * 0.86f)
        lineTo(left + width * 0.2f, o.y + s * 0.94f)
        lineTo(left, o.y + s * 0.94f)
        close()
    }
    drawPath(shape, color, style = stroke)
    // Label and grip lines.
    drawRoundRect(color, Offset(left + s * 0.1f, o.y + s * 0.16f), Size(width - s * 0.2f, s * 0.4f), CornerRadius(s * 0.03f), style = stroke)
    for (line in 0 until 3) {
        val y = o.y + s * (0.66f + line * 0.06f)
        drawLine(color, Offset(left + s * 0.16f, y), Offset(left + width - s * 0.16f, y), stroke.width * 0.7f)
    }
}
