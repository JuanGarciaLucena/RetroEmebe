package com.emebesoft.retroemebe.ui.components

import android.content.Context
import android.graphics.Picture
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Console pictures shipped in assets/systems/<system id>.svg. They come from the
 * "recalbox Next 2025" theme (CC BY-NC-ND 4.0) and are used exactly as published:
 * they are drawn as vectors, so they stay sharp at any size.
 */
private object SystemPictures {
    private val cache = HashMap<String, Picture?>()

    @Synchronized
    fun get(context: Context, systemId: String): Picture? = cache.getOrPut(systemId) {
        runCatching {
            val svg = SVG.getFromAsset(context.assets, "systems/$systemId.svg")
            val box = svg.documentViewBox
            if (box != null && box.width() > 0 && box.height() > 0) {
                svg.renderToPicture(box.width().toInt(), box.height().toInt())
            } else {
                svg.renderToPicture()
            }
        }.getOrNull()
    }
}

/** The system's console, scaled to fit and centred. Draws nothing if there is no picture for it. */
@Composable
internal fun SystemImage(systemId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val picture by produceState<Picture?>(null, systemId) {
        value = withContext(Dispatchers.IO) { SystemPictures.get(context.applicationContext, systemId) }
    }
    Canvas(modifier) {
        val image = picture ?: return@Canvas
        if (image.width <= 0 || image.height <= 0) return@Canvas
        val scale = min(size.width / image.width, size.height / image.height)
        val left = (size.width - image.width * scale) / 2f
        val top = (size.height - image.height * scale) / 2f
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.translate(left, top)
            native.scale(scale, scale)
            native.drawPicture(image)
            native.restore()
        }
    }
}
