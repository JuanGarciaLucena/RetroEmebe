package com.emebesoft.retroemebe.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import java.io.File

/** Legacy storage permission: this APK reads ROM folders through file paths on Android 9 and 10. */
internal class StorageAccess(context: Context) {
    private val context = context.applicationContext

    val supported: Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q

    fun canRead(): Boolean = supported &&
        context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED
}

internal fun storageRoots(context: Context): List<File> {
    val internal = Environment.getExternalStorageDirectory()
    val removable = context.getExternalFilesDirs(null)
        .filterNotNull()
        .mapNotNull { appDir ->
            val path = appDir.absolutePath
            val separator = path.lastIndexOf("/Android/data/")
            if (separator > 0) File(path.substring(0, separator)) else null
        }
    val mounted = File("/storage").listFiles().orEmpty()
        .filter { it.name !in setOf("emulated", "self") && it.isDirectory && it.canRead() }
    return (listOf(internal) + removable + mounted).distinctBy { it.canonicalPath }
}
