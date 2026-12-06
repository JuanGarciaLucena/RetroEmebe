package com.emebesoft.retroemebe.ui.tutorial

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

internal enum class TutorialIcon { DOCUMENT, COMPUTER, FOLDER, IMAGE, TV, USB, CODE }

/** RetroEmebe's own line icons for the tutorial, inside a round badge. */
@Composable
internal fun TutorialIconBadge(icon: TutorialIcon, accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = minOf(size.width, size.height)
        val o = Offset((size.width - s) / 2f, (size.height - s) / 2f)
        drawCircle(accent.copy(alpha = 0.14f), s / 2f, Offset(o.x + s / 2f, o.y + s / 2f))
        drawCircle(accent.copy(alpha = 0.5f), s / 2f, Offset(o.x + s / 2f, o.y + s / 2f), style = Stroke(s * 0.015f))
        // The drawing fills the middle of the badge.
        val inner = s * 0.5f
        val io = Offset(o.x + (s - inner) / 2f, o.y + (s - inner) / 2f)
        val stroke = Stroke(width = inner * 0.06f, cap = StrokeCap.Round)
        when (icon) {
            TutorialIcon.DOCUMENT -> document(io, inner, accent, stroke)
            TutorialIcon.COMPUTER -> computer(io, inner, accent, stroke)
            TutorialIcon.FOLDER -> folder(io, inner, accent, stroke)
            TutorialIcon.IMAGE -> image(io, inner, accent, stroke)
            TutorialIcon.TV -> tv(io, inner, accent, stroke)
            TutorialIcon.USB -> usb(io, inner, accent, stroke)
            TutorialIcon.CODE -> code(io, inner, accent, stroke)
        }
    }
}

private fun DrawScope.document(o: Offset, s: Float, c: Color, st: Stroke) {
    val page = Path().apply {
        moveTo(o.x + s * 0.18f, o.y)
        lineTo(o.x + s * 0.62f, o.y)
        lineTo(o.x + s * 0.82f, o.y + s * 0.2f)
        lineTo(o.x + s * 0.82f, o.y + s)
        lineTo(o.x + s * 0.18f, o.y + s)
        close()
    }
    drawPath(page, c, style = st)
    for (i in 0 until 4) {
        val y = o.y + s * (0.38f + i * 0.15f)
        drawLine(c, Offset(o.x + s * 0.3f, y), Offset(o.x + s * (if (i == 3) 0.52f else 0.7f), y), st.width, StrokeCap.Round)
    }
}

private fun DrawScope.computer(o: Offset, s: Float, c: Color, st: Stroke) {
    drawRoundRect(c, Offset(o.x, o.y + s * 0.05f), Size(s, s * 0.62f), CornerRadius(s * 0.06f), style = st)
    drawLine(c, Offset(o.x + s * 0.5f, o.y + s * 0.67f), Offset(o.x + s * 0.5f, o.y + s * 0.85f), st.width)
    drawLine(c, Offset(o.x + s * 0.28f, o.y + s * 0.88f), Offset(o.x + s * 0.72f, o.y + s * 0.88f), st.width, StrokeCap.Round)
    // A magnifying glass on screen: the scraper looking games up.
    drawCircle(c, s * 0.12f, Offset(o.x + s * 0.45f, o.y + s * 0.33f), style = st)
    drawLine(c, Offset(o.x + s * 0.54f, o.y + s * 0.42f), Offset(o.x + s * 0.66f, o.y + s * 0.54f), st.width, StrokeCap.Round)
}

private fun DrawScope.folder(o: Offset, s: Float, c: Color, st: Stroke) {
    val shape = Path().apply {
        moveTo(o.x, o.y + s * 0.15f)
        lineTo(o.x + s * 0.38f, o.y + s * 0.15f)
        lineTo(o.x + s * 0.48f, o.y + s * 0.28f)
        lineTo(o.x + s, o.y + s * 0.28f)
        lineTo(o.x + s, o.y + s * 0.9f)
        lineTo(o.x, o.y + s * 0.9f)
        close()
    }
    drawPath(shape, c, style = st)
    // A small document going in.
    drawRoundRect(c, Offset(o.x + s * 0.36f, o.y + s * 0.42f), Size(s * 0.28f, s * 0.34f), CornerRadius(s * 0.03f), style = st)
}

private fun DrawScope.image(o: Offset, s: Float, c: Color, st: Stroke) {
    drawRoundRect(c, Offset(o.x, o.y + s * 0.1f), Size(s, s * 0.8f), CornerRadius(s * 0.06f), style = st)
    drawCircle(c, s * 0.08f, Offset(o.x + s * 0.28f, o.y + s * 0.34f))
    val hills = Path().apply {
        moveTo(o.x + s * 0.08f, o.y + s * 0.8f)
        lineTo(o.x + s * 0.38f, o.y + s * 0.5f)
        lineTo(o.x + s * 0.58f, o.y + s * 0.68f)
        lineTo(o.x + s * 0.72f, o.y + s * 0.54f)
        lineTo(o.x + s * 0.92f, o.y + s * 0.8f)
    }
    drawPath(hills, c, style = st)
}

private fun DrawScope.tv(o: Offset, s: Float, c: Color, st: Stroke) {
    drawRoundRect(c, Offset(o.x, o.y + s * 0.08f), Size(s, s * 0.66f), CornerRadius(s * 0.05f), style = st)
    drawLine(c, Offset(o.x + s * 0.3f, o.y + s * 0.9f), Offset(o.x + s * 0.7f, o.y + s * 0.9f), st.width, StrokeCap.Round)
    // A game card on screen: cover on the left, text lines on the right.
    drawRect(c, Offset(o.x + s * 0.12f, o.y + s * 0.2f), Size(s * 0.22f, s * 0.42f), style = st)
    for (i in 0 until 3) {
        val y = o.y + s * (0.27f + i * 0.13f)
        drawLine(c, Offset(o.x + s * 0.44f, y), Offset(o.x + s * (if (i == 0) 0.84f else 0.74f), y), st.width, StrokeCap.Round)
    }
}

private fun DrawScope.usb(o: Offset, s: Float, c: Color, st: Stroke) {
    drawRoundRect(c, Offset(o.x + s * 0.28f, o.y + s * 0.3f), Size(s * 0.44f, s * 0.66f), CornerRadius(s * 0.08f), style = st)
    drawRect(c, Offset(o.x + s * 0.36f, o.y + s * 0.04f), Size(s * 0.28f, s * 0.26f), style = st)
    drawRect(c, Offset(o.x + s * 0.42f, o.y + s * 0.12f), Size(s * 0.05f, s * 0.07f))
    drawRect(c, Offset(o.x + s * 0.53f, o.y + s * 0.12f), Size(s * 0.05f, s * 0.07f))
}

private fun DrawScope.code(o: Offset, s: Float, c: Color, st: Stroke) {
    val left = Path().apply {
        moveTo(o.x + s * 0.3f, o.y + s * 0.22f)
        lineTo(o.x + s * 0.04f, o.y + s * 0.5f)
        lineTo(o.x + s * 0.3f, o.y + s * 0.78f)
    }
    val right = Path().apply {
        moveTo(o.x + s * 0.7f, o.y + s * 0.22f)
        lineTo(o.x + s * 0.96f, o.y + s * 0.5f)
        lineTo(o.x + s * 0.7f, o.y + s * 0.78f)
    }
    drawPath(left, c, style = st)
    drawPath(right, c, style = st)
    drawLine(c, Offset(o.x + s * 0.58f, o.y + s * 0.14f), Offset(o.x + s * 0.42f, o.y + s * 0.86f), st.width, StrokeCap.Round)
}
