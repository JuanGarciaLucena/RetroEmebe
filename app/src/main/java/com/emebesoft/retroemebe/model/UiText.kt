package com.emebesoft.retroemebe.model

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.io.IOException

/**
 * A text to show, created where there is no Context (ViewModels, data): the id of a text of
 * strings.xml with its arguments (which may be UiText too), or a text that does not come from the
 * app, such as a system or server message. The screen turns it into a String (ui/components/UiTexts.kt).
 */
internal sealed interface UiText {
    data class Raw(val value: String) : UiText {
        /** The text itself, so error traces carrying it stay readable. */
        override fun toString(): String = value
    }
    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText

    /** A text of strings.xml that changes with [count] ("1 fichero", "3 ficheros"). */
    data class Plural(@PluralsRes val id: Int, val count: Int, val args: List<Any> = emptyList()) : UiText

    companion object {
        fun res(@StringRes id: Int, vararg args: Any): UiText = Res(id, args.toList())

        fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): UiText = Plural(id, count, args.toList())
    }
}

/** An error whose message is meant for the user. Open, so errors told apart by type can carry one too. */
internal open class UiTextException(val text: UiText) : Exception(text.toString())

/** The same for input/output errors, which some code catches as IOException. */
internal class UiTextIOException(val text: UiText) : IOException(text.toString())

/** Like check(): throws a [UiTextException] with [text] when [value] is false. */
internal inline fun checkUi(value: Boolean, text: () -> UiText) {
    if (!value) throw UiTextException(text())
}

/** The message of an error for the user: its own text, the system's message, or [fallback]. */
internal fun Throwable.toUiText(@StringRes fallback: Int): UiText = when (this) {
    is UiTextException -> text
    is UiTextIOException -> text
    else -> message?.takeIf { it.isNotBlank() }?.let(UiText::Raw) ?: UiText.res(fallback)
}
