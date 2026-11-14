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

    fun canWrite(): Boolean = supported &&
        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED

    companion object {
        /** Both are asked together; reading is enough for the library, writing is for copying ROMs. */
        val permissions = arrayOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        )
    }
}

/** Lists storage locations and subfolders for the folder picker. */
internal class FolderBrowser(context: Context) {
    private val context = context.applicationContext

    fun roots(): List<File> = storageRoots(context)

    fun list(directory: File): List<File> {
        val entries = checkNotNull(directory.listFiles()) { "No se puede abrir esta carpeta." }
        return entries.filter { it.isDirectory && !it.isHidden }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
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
