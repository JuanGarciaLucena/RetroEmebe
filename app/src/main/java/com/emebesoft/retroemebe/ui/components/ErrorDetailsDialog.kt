package com.emebesoft.retroemebe.ui.components

import android.graphics.Typeface
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/** Scrollable monospace text, used for stack traces. Shown while it is in the composition. */
@Composable
internal fun ErrorDetailsDialog(title: String, details: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val currentOnClose by rememberUpdatedState(onClose)
    DisposableEffect(title, details) {
        val padding = (20 * context.resources.displayMetrics.density).toInt()
        val content = ScrollView(context).apply {
            isFocusable = true
            addView(TextView(context).apply {
                text = details
                textSize = 14f
                typeface = Typeface.MONOSPACE
                setPadding(padding, padding, padding, padding)
            })
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(content)
            .setPositiveButton("Cerrar", null)
            .setOnDismissListener { currentOnClose() }
            .show()
        content.requestFocus()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}
