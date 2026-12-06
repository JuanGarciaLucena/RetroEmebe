package com.emebesoft.retroemebe.data.pc

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import com.emebesoft.retroemebe.model.UiTextException
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import java.io.InputStream
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.TimeUnit

/** A file or folder in the PC's shared folder. [path] is relative to the share, with backslashes. */
internal data class RemoteEntry(
    val name: String,
    val path: String,
    val directory: Boolean,
    val size: Long,
)

/**
 * Connection to a Windows shared folder (SMB 2/3). Not thread-safe and blocking:
 * call it from one background coroutine at a time.
 */
internal class PcShareClient {
    // Created on first use: versions without PC copy never load the SMB library.
    private val client by lazy {
        SMBClient(
            SmbConfig.builder()
                .withTimeout(30, TimeUnit.SECONDS)
                .withSoTimeout(60, TimeUnit.SECONDS)
                .build()
        )
    }
    private var connection: Connection? = null
    private var session: Session? = null
    private var share: DiskShare? = null

    /** [user] may be "DOMAIN\user"; an empty user tries a guest connection. */
    fun connect(host: String, shareName: String, user: String, password: String) {
        close()
        val connection = client.connect(host.trim())
        try {
            val auth = when {
                user.isBlank() -> AuthenticationContext.guest()
                '\\' in user -> AuthenticationContext(
                    user.substringAfter('\\'), password.toCharArray(), user.substringBefore('\\'),
                )
                else -> AuthenticationContext(user.trim(), password.toCharArray(), null)
            }
            val session = connection.authenticate(auth)
            val share = session.connectShare(shareName.trim().trim('\\', '/')) as? DiskShare
                ?: throw UiTextException(UiText.res(R.string.pc_error_not_disk_share))
            this.connection = connection
            this.session = session
            this.share = share
        } catch (failure: Exception) {
            runCatching { connection.close() }
            throw failure
        }
    }

    /** Folders first, then files, both alphabetically. Hidden and system entries are skipped. */
    fun list(path: String): List<RemoteEntry> {
        val share = share ?: throw UiTextException(UiText.res(R.string.pc_error_not_connected))
        val skip = FileAttributes.FILE_ATTRIBUTE_HIDDEN.value or FileAttributes.FILE_ATTRIBUTE_SYSTEM.value
        return share.list(path)
            .filter { it.fileName != "." && it.fileName != ".." && (it.fileAttributes and skip) == 0L }
            .map { info ->
                RemoteEntry(
                    name = info.fileName,
                    path = if (path.isEmpty()) info.fileName else "$path\\${info.fileName}",
                    directory = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L,
                    size = info.endOfFile,
                )
            }
            .sortedWith(compareBy<RemoteEntry> { !it.directory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    fun <T> read(path: String, block: (InputStream) -> T): T {
        val share = share ?: throw UiTextException(UiText.res(R.string.pc_error_not_connected))
        return share.openFile(
            path,
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        ).use { file -> file.inputStream.use(block) }
    }

    /** False once the PC closed the session, for example after a long idle time. */
    fun isConnected(): Boolean = connection?.isConnected == true && share?.isConnected == true

    fun close() {
        runCatching { share?.close() }
        runCatching { session?.logoff() }
        runCatching { connection?.close() }
        share = null
        session = null
        connection = null
    }
}

/** Short explanation for the user of the usual SMB failures. */
internal fun describeSmbError(problem: Throwable): UiText {
    if (problem is UiTextException) return problem.text
    val text = generateSequence(problem) { it.cause }.joinToString(" ") { "${it.javaClass.simpleName} ${it.message}" }
    return when {
        "LOGON_FAILURE" in text -> UiText.res(R.string.pc_error_logon)
        "BAD_NETWORK_NAME" in text -> UiText.res(R.string.pc_error_share_not_found)
        "ACCESS_DENIED" in text -> UiText.res(R.string.pc_error_access_denied)
        "UnknownHost" in text -> UiText.res(R.string.pc_error_unknown_host)
        "ConnectException" in text || "SocketTimeout" in text || "NoRouteToHost" in text ->
            UiText.res(R.string.pc_error_connect)
        else -> UiText.Raw(problem.message ?: problem.javaClass.simpleName)
    }
}
