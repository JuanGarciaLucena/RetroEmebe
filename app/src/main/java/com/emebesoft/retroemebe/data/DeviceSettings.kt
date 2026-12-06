package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Opens the device's own Settings app, from which every section can be reached. */
internal class DeviceSettings(context: Context) {
    private val context = context.applicationContext

    /** Returns null when Settings opened, or a message explaining why it could not. */
    fun open(): UiText? {
        val candidates = listOf(
            Intent(Settings.ACTION_SETTINGS),
            // Android TV settings, in case a launcher hides the generic entry point.
            Intent().setClassName("com.android.tv.settings", "com.android.tv.settings.MainSettings"),
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return null
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        return UiText.res(R.string.device_settings_error)
    }
}
