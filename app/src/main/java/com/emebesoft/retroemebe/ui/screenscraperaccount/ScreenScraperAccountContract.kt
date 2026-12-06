package com.emebesoft.retroemebe.ui.screenscraperaccount

import androidx.annotation.StringRes
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.data.ScreenScraperCredentials

internal enum class ScreenScraperField(@StringRes val title: Int, @StringRes val hint: Int, val secret: Boolean = false) {
    USER(R.string.screenscraper_field_user, R.string.screenscraper_field_user_hint),
    PASSWORD(R.string.screenscraper_field_password, R.string.screenscraper_field_password_hint, secret = true),
    DEV_ID(R.string.screenscraper_field_dev_id, R.string.screenscraper_field_dev_id_hint),
    DEV_PASSWORD(R.string.screenscraper_field_dev_password, R.string.screenscraper_field_dev_password_hint, secret = true),
}

internal data class ScreenScraperAccountState(
    val credentials: ScreenScraperCredentials = ScreenScraperCredentials("", "", "", ""),
    val editing: ScreenScraperField? = null,
    val testing: Boolean = false,
    val result: UiText? = null,
    val error: UiText? = null,
    /** The developer credentials come with the app: only the user's own account is asked. */
    val developerBuiltIn: Boolean = false,
) {
    /** The fields to fill in on this version. */
    val fields: List<ScreenScraperField>
        get() = if (developerBuiltIn) listOf(ScreenScraperField.USER, ScreenScraperField.PASSWORD)
        else ScreenScraperField.entries

    fun value(field: ScreenScraperField): String = when (field) {
        ScreenScraperField.USER -> credentials.user
        ScreenScraperField.PASSWORD -> credentials.password
        ScreenScraperField.DEV_ID -> credentials.devId
        ScreenScraperField.DEV_PASSWORD -> credentials.devPassword
    }

    /** What the row shows: secrets as dots; null for an empty field (the screen says so). */
    fun shown(field: ScreenScraperField): String? {
        val value = value(field)
        return when {
            value.isBlank() -> null
            field.secret -> "•".repeat(minOf(value.length, 8))
            else -> value
        }
    }
}

internal sealed interface ScreenScraperAccountIntent {
    data object Open : ScreenScraperAccountIntent
    data class Edit(val field: ScreenScraperField) : ScreenScraperAccountIntent
    data class Submit(val value: String) : ScreenScraperAccountIntent
    data object DismissField : ScreenScraperAccountIntent
    data object Test : ScreenScraperAccountIntent
    data object Clear : ScreenScraperAccountIntent
    data object Back : ScreenScraperAccountIntent
}

internal sealed interface ScreenScraperAccountEffect {
    data object Closed : ScreenScraperAccountEffect
}
