package com.emebesoft.retroemebe.data.pc

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Last connection used, and the ROM folder access granted through Android's folder picker. */
internal class PcShareSettings(context: Context) {
    private val context = context.applicationContext
    // Private to the app. The password is stored as typed: this is a personal, single-user device.
    private val preferences = context.getSharedPreferences("pc-share", Context.MODE_PRIVATE)

    val host: String get() = preferences.getString("host", null).orEmpty()
    val share: String get() = preferences.getString("share", null).orEmpty()
    val user: String get() = preferences.getString("user", null).orEmpty()
    val password: String get() = preferences.getString("password", null).orEmpty()

    fun save(host: String, share: String, user: String, password: String) {
        preferences.edit()
            .putString("host", host)
            .putString("share", share)
            .putString("user", user)
            .putString("password", password)
            .apply()
    }

    fun treeUri(): Uri? = preferences.getString("treeUri", null)?.let(Uri::parse)

    /** Keeps the access across restarts. Throws SecurityException if Android did not grant it. */
    fun saveTreeUri(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        preferences.edit().putString("treeUri", uri.toString()).apply()
    }
}
