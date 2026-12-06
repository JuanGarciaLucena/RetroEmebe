package com.emebesoft.retroemebe.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Picture
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Console pictures shipped in assets/systems/<system id>.svg. They come from the
 * "recalbox Next 2025" theme (CC BY-NC-ND 4.0) and are used exactly as published.
 *
 * Each SVG is turned into a bitmap once, at the size it is shown: replaying the vectors on
 * every frame is too much for the GPU of TV boxes, while a bitmap costs almost nothing to draw.
 */
private object SystemPictures {
    private val pictures = HashMap<String, Picture?>()
    /** Bitmaps by "id@widthxheight"; about 24 MB at most. */
    private val bitmaps = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    @Synchronized
    private fun picture(context: Context, systemId: String): Picture? = pictures.getOrPut(systemId) {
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

    /** The console scaled to fit [size] and centred, or null if there is no picture for it. */
    fun bitmap(context: Context, systemId: String, size: IntSize): Bitmap? {
        if (size.width <= 0 || size.height <= 0) return null
        val key = "$systemId@${size.width}x${size.height}"
        bitmaps.get(key)?.let { return it }
        val image = picture(context, systemId) ?: return null
        if (image.width <= 0 || image.height <= 0) return null
        val scale = min(size.width.toFloat() / image.width, size.height.toFloat() / image.height)
        val width = (image.width * scale).roundToInt().coerceAtLeast(1)
        val height = (image.height * scale).roundToInt().coerceAtLeast(1)
        val bitmap = runCatching { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        AndroidCanvas(bitmap).apply {
            scale(scale, scale)
            drawPicture(image)
        }
        bitmaps.put(key, bitmap)
        return bitmap
    }
}

/** The system's console, scaled to fit and centred. Draws nothing if there is no picture for it. */
@Composable
internal fun SystemImage(systemId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    var size by remember { mutableStateOf(IntSize.Zero) }
    val bitmap by produceState<ImageBitmap?>(null, systemId, size) {
        value = withContext(Dispatchers.Default) {
            runCatching { SystemPictures.bitmap(context, systemId, size)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(modifier.onSizeChanged { size = it }, contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it, contentDescription = null) }
    }
}
