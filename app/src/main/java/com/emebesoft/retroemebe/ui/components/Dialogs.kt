package com.emebesoft.retroemebe.ui.components

import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/** Single-line text input that works with the TV remote. Shown while it is in the composition. */
@Composable
internal fun TextInputDialog(
    title: String,
    value: String,
    hint: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val currentOnSubmit by rememberUpdatedState(onSubmit)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(title) {
        val input = EditText(context).apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setHint(hint)
            setText(value)
            setSelection(length())
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(input)
            .setNegativeButton("Cancelar") { _, _ -> currentOnDismiss() }
            .setPositiveButton("Aceptar") { _, _ -> currentOnSubmit(input.text.toString().trim()) }
            .setOnDismissListener { currentOnDismiss() }
            .create()
        dialog.show()
        input.requestFocus()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}

/** Yes/no confirmation. Shown while it is in the composition. */
@Composable
internal fun ConfirmDialog(
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(title) {
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton(confirmLabel) { _, _ -> currentOnConfirm() }
            .setOnDismissListener { currentOnDismiss() }
            .show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}
