package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextException
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import java.io.File

/**
 * Access to ROM folders through file paths. Android 9 and 10: the storage permission.
 * Android 11 and later: "access to all files", which the user turns on in Settings; it is the
 * only way to read any file (ZIPs, gamelist.xml…) on USB drives by path, as RetroArch needs.
 */
internal class StorageAccess(context: Context) {
    private val context = context.applicationContext

    val supported: Boolean = true

    /** Android 11+: the access is granted in Settings, not with a permission dialog. */
    val needsAllFilesAccess: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun canRead(): Boolean = if (needsAllFilesAccess) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    fun canWrite(): Boolean = if (needsAllFilesAccess) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Settings screens where the user grants "access to all files", most specific first: some TVs
     * lack the first ones, and the app's own details page is the last resort.
     */
    fun allFilesAccessIntents(): List<Intent> {
        val app = Uri.parse("package:${context.packageName}")
        return listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app),
        )
    }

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
        val entries = directory.listFiles() ?: throw UiTextException(UiText.res(R.string.rom_folder_error_open))
        return entries.filter { it.isDirectory && !it.isHidden }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }
}

/**
 * The device's shared storage ("/storage/emulated/0"). Android deprecated this call in favour of
 * MediaStore and the folder picker, but RetroEmebe reads ROM folders, gamelists and RetroArch's
 * files by path, which "access to all files" allows and those APIs do not: there is no replacement.
 */
@Suppress("DEPRECATION")
internal fun sharedStorage(): File = Environment.getExternalStorageDirectory()

internal fun storageRoots(context: Context): List<File> {
    val internal = sharedStorage()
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
