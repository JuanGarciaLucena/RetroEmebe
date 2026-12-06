package com.emebesoft.retroemebe.ui.components

import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.R
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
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
    secret: Boolean = false,
) {
    val context = LocalContext.current
    val currentOnSubmit by rememberUpdatedState(onSubmit)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    // Read here: the dialog is built outside the composition.
    val accept = stringResource(R.string.common_accept)
    val cancel = stringResource(R.string.common_cancel)
    DisposableEffect(title) {
        val input = EditText(context).apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or
                (if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
            setHint(hint)
            setText(value)
            setSelection(length())
            // The keyboard's own confirm key accepts the text: on a TV the dialog buttons
            // are often hidden behind the keyboard or out of reach of the remote.
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setImeActionLabel(accept, EditorInfo.IME_ACTION_DONE)
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(input)
            .setNegativeButton(cancel) { _, _ -> currentOnDismiss() }
            .setPositiveButton(accept) { _, _ -> currentOnSubmit(input.text.toString().trim()) }
            .setOnDismissListener { currentOnDismiss() }
            .create()
        input.setOnEditorActionListener { _, actionId, event ->
            val confirm = actionId == EditorInfo.IME_ACTION_DONE ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (confirm) {
                currentOnSubmit(input.text.toString().trim())
                dialog.dismiss()
            }
            confirm
        }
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
    val cancel = stringResource(R.string.common_cancel)
    DisposableEffect(title) {
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setNegativeButton(cancel, null)
            .setPositiveButton(confirmLabel) { _, _ -> currentOnConfirm() }
            .setOnDismissListener { currentOnDismiss() }
            .show()
        onDispose {
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
}
