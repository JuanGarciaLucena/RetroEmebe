package com.emebesoft.retroemebe.data

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextException
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

/** A folder inside the ROM folder where files can be written. */
internal interface RomFolder {
    /** Creates the file, or replaces it if it already exists. */
    fun create(name: String): OutputStream
    fun delete(name: String)
}

/**
 * Android only lets apps write on USB drives and SD cards through a folder the user picks
 * in the system folder picker. Internal storage can be written directly.
 */
internal class RomFolders(context: Context) {
    private val context = context.applicationContext

    /**
     * Returns the folder [relative] inside [root], or null when it cannot be written directly
     * and there is no folder access granted ([treeUri]) that allows it.
     */
    fun open(root: String, relative: String, treeUri: Uri?): RomFolder? {
        val directory = File(root, relative)
        if (canWriteDirectly(directory)) return FileRomFolder(directory)
        val tree = treeUri?.let { DocumentFile.fromTreeUri(context, it) } ?: return null
        if (!tree.canWrite()) return null
        var folder: DocumentFile = tree
        for (part in relative.split('/', '\\').filter { it.isNotBlank() }) {
            folder = folder.findFile(part)?.takeIf { it.isDirectory }
                ?: folder.createDirectory(part)
                ?: return null
        }
        return DocumentRomFolder(context.contentResolver, folder)
    }

    private fun canWriteDirectly(directory: File): Boolean {
        directory.mkdirs()
        if (!directory.isDirectory) return false
        val probe = File(directory, ".retroemebe-write-test")
        return try {
            FileOutputStream(probe).use { it.write(0) }
            true
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        } finally {
            probe.delete()
        }
    }
}

private class FileRomFolder(private val directory: File) : RomFolder {
    override fun create(name: String): OutputStream = FileOutputStream(File(directory, name))
    override fun delete(name: String) {
        File(directory, name).delete()
    }
}

private class DocumentRomFolder(
    private val resolver: ContentResolver,
    private val directory: DocumentFile,
) : RomFolder {
    override fun create(name: String): OutputStream {
        val file = directory.findFile(name)
            ?: directory.createFile("application/octet-stream", name)
            ?: throw UiTextException(UiText.res(R.string.rom_folder_error_create, name))
        return resolver.openOutputStream(file.uri, "wt")
            ?: throw UiTextException(UiText.res(R.string.rom_folder_error_write, name))
    }

    override fun delete(name: String) {
        directory.findFile(name)?.delete()
    }
}
