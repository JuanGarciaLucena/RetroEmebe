package com.emebesoft.retroemebe.ui.pccopy

import androidx.annotation.StringRes
import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import android.net.Uri
import com.emebesoft.retroemebe.model.KnownSystem
import com.emebesoft.retroemebe.data.pc.RemoteEntry
import com.emebesoft.retroemebe.model.knownSystem

internal enum class PcField(@StringRes val title: Int, @StringRes val hint: Int, val secret: Boolean = false) {
    HOST(R.string.pc_copy_field_host, R.string.pc_copy_field_host_hint),
    SHARE(R.string.pc_copy_field_share, R.string.pc_copy_field_share_hint),
    USER(R.string.pc_copy_field_user, R.string.pc_copy_field_user_hint),
    PASSWORD(R.string.pc_copy_field_password, R.string.pc_copy_field_password_hint, secret = true),
}

/** [Home] is the "not connected" landing; [Connect] is the connection form. */
internal enum class PcStep { Home, Connect, Browse, Copying, Done }

internal data class CopyProgress(
    val fileIndex: Int,
    val fileCount: Int,
    val fileName: String,
    val copiedBytes: Long,
    val totalBytes: Long,
)

internal data class PcCopyState(
    val step: PcStep = PcStep.Home,
    /** The connection is kept while the app is open, so the section reopens in the PC folder. */
    val connected: Boolean = false,
    val host: String = "",
    val share: String = "",
    val user: String = "",
    val password: String = "",
    val editingField: PcField? = null,
    /** Connecting or reading a folder. */
    val busy: Boolean = false,
    /** Folder on the PC, relative to the share; empty is the share itself. */
    val path: String = "",
    val entries: List<RemoteEntry> = emptyList(),
    val selected: Set<String> = emptySet(),
    val destinationKey: String? = null,
    val choosingDestination: Boolean = false,
    /** Systems that already have a folder, to tell them apart in the destination list. */
    val existingKeys: Set<String> = emptySet(),
    val progress: CopyProgress? = null,
    val copiedCount: Int = 0,
    /** The ROM folder is on a drive Android only lets us write through the folder picker. */
    val needsFolderAccess: Boolean = false,
    val error: UiText? = null,
) {
    val selectedFiles: List<RemoteEntry> get() = entries.filter { !it.directory && it.path in selected }

    val destination: KnownSystem? get() = destinationKey?.let(::knownSystem)

    fun value(field: PcField): String = when (field) {
        PcField.HOST -> host
        PcField.SHARE -> share
        PcField.USER -> user
        PcField.PASSWORD -> password
    }
}

internal sealed interface PcCopyIntent {
    data object Open : PcCopyIntent
    data object GoToConnection : PcCopyIntent
    data object Disconnect : PcCopyIntent
    data class EditField(val field: PcField) : PcCopyIntent
    data class SubmitField(val value: String) : PcCopyIntent
    data object DismissField : PcCopyIntent
    data object Connect : PcCopyIntent
    data class OpenFolder(val path: String) : PcCopyIntent
    data object Up : PcCopyIntent
    data class ToggleFile(val path: String) : PcCopyIntent
    /** Marks every file of the folder, or unmarks them if they already were. */
    data object SelectAll : PcCopyIntent
    data object ChooseDestination : PcCopyIntent
    data class PickDestination(val key: String) : PcCopyIntent
    data object DismissDestination : PcCopyIntent
    data object StartCopy : PcCopyIntent
    data object CancelCopy : PcCopyIntent
    data object CopyMore : PcCopyIntent
    data object RequestFolderAccess : PcCopyIntent
    /** [uri] is null when the user backed out, or when the TV has no folder picker ([unavailable]). */
    data class FolderAccessResult(val uri: Uri?, val unavailable: Boolean = false) : PcCopyIntent
    data object Back : PcCopyIntent
    data object Close : PcCopyIntent
}

internal sealed interface PcCopyEffect {
    /** [copied] tells the library to analyse the ROM folder again. */
    data class Closed(val copied: Boolean) : PcCopyEffect
    data object RequestStoragePermission : PcCopyEffect
    data object RequestFolderAccess : PcCopyEffect
}
