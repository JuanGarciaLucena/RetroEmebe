package com.emebesoft.retroemebe.data.pc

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
import java.io.IOException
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
    private val client = SMBClient(
        SmbConfig.builder()
            .withTimeout(30, TimeUnit.SECONDS)
            .withSoTimeout(60, TimeUnit.SECONDS)
            .build()
    )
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
                ?: throw IOException("Esa carpeta compartida no es una carpeta de archivos.")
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
        val share = checkNotNull(share) { "No hay conexión con el PC." }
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
        val share = checkNotNull(share) { "No hay conexión con el PC." }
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

/** Short Spanish explanation for the usual SMB failures. */
internal fun describeSmbError(problem: Throwable): String {
    val text = generateSequence(problem) { it.cause }.joinToString(" ") { "${it.javaClass.simpleName} ${it.message}" }
    return when {
        "LOGON_FAILURE" in text -> "Usuario o contraseña incorrectos."
        "BAD_NETWORK_NAME" in text -> "En ese PC no hay ninguna carpeta compartida con ese nombre."
        "ACCESS_DENIED" in text -> "Ese usuario no tiene permiso para leer la carpeta compartida."
        "UnknownHost" in text -> "No se encuentra el equipo. Prueba con la IP del PC en lugar de su nombre."
        "ConnectException" in text || "SocketTimeout" in text || "NoRouteToHost" in text ->
            "No se pudo conectar con el PC. Comprueba la IP, que esté encendido y que el uso compartido esté activado."
        else -> problem.message ?: problem.javaClass.simpleName
    }
}
