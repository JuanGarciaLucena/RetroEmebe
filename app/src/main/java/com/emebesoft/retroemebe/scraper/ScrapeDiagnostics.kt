package com.emebesoft.retroemebe.scraper

import android.graphics.Typeface
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun ScrapeErrorDialog(
    details: String,
    title: String = "Error de scraping",
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    DisposableEffect(details, title) {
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
            .setOnDismissListener { onClose() }
            .show()
        content.requestFocus()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}
