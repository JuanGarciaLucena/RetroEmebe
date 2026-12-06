package com.emebesoft.retroemebe.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.emebesoft.retroemebe.model.UiText

/** The text of a [UiText], in the app's language. */
@Composable
internal fun UiText.asString(): String = when (this) {
    is UiText.Raw -> value
    is UiText.Res -> {
        val resolved = args.map { if (it is UiText) it.asString() else it }
        stringResource(id, *resolved.toTypedArray())
    }
    is UiText.Plural -> {
        val resolved = args.map { if (it is UiText) it.asString() else it }
        pluralStringResource(id, count, *resolved.toTypedArray())
    }
}
