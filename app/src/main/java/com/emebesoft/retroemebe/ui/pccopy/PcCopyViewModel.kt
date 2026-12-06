package com.emebesoft.retroemebe.ui.pccopy

import com.emebesoft.retroemebe.R
import com.emebesoft.retroemebe.model.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emebesoft.retroemebe.data.RomFolder
import com.emebesoft.retroemebe.data.RomFolders
import com.emebesoft.retroemebe.data.StorageAccess
import com.emebesoft.retroemebe.data.SystemRepository
import com.emebesoft.retroemebe.data.pc.PcShareClient
import com.emebesoft.retroemebe.data.pc.PcConnection
import com.emebesoft.retroemebe.data.pc.PcShareSettings
import com.emebesoft.retroemebe.data.pc.RemoteEntry
import com.emebesoft.retroemebe.data.pc.describeSmbError
import com.emebesoft.retroemebe.model.folderKey
import com.emebesoft.retroemebe.model.knownSystems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

@HiltViewModel
internal class PcCopyViewModel @Inject constructor(
    private val settings: PcShareSettings,
    private val systems: SystemRepository,
    private val folders: RomFolders,
    private val storage: StorageAccess,
) : ViewModel() {
    private val client = PcShareClient()
    // The SMB client handles one request at a time.
    private val clientLock = Mutex()

    /** The last connection, read from disk once at start and kept in step with every save. */
    private var saved = PcConnection()

    private val _state = MutableStateFlow(savedConnection())
    val state: StateFlow<PcCopyState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            saved = settings.load()
            // Fill the form only if nothing has been typed or connected meanwhile.
            _state.update { state ->
                val typed = listOf(state.host, state.share, state.user, state.password).any { it.isNotBlank() }
                if (state.connected || typed) state
                else state.copy(host = saved.host, share = saved.share, user = saved.user, password = saved.password)
            }
        }
    }

    private val _effects = Channel<PcCopyEffect>(Channel.BUFFERED)
    val effects: Flow<PcCopyEffect> = _effects.receiveAsFlow()

    private var job: Job? = null
    private var copiedAnything = false

    fun onIntent(intent: PcCopyIntent) {
        when (intent) {
            PcCopyIntent.Open -> open()
            PcCopyIntent.GoToConnection -> _state.update { it.copy(step = PcStep.Connect, error = null) }
            PcCopyIntent.Disconnect -> {
                job?.cancel()
                disconnect()
                _state.update {
                    it.copy(connected = false, step = PcStep.Connect, path = "", entries = emptyList(), selected = emptySet())
                }
            }
            is PcCopyIntent.EditField -> _state.update { it.copy(editingField = intent.field) }
            is PcCopyIntent.SubmitField -> submitField(intent.value)
            PcCopyIntent.DismissField -> _state.update { it.copy(editingField = null) }
            PcCopyIntent.Connect -> connect()
            is PcCopyIntent.OpenFolder -> browse(intent.path)
            PcCopyIntent.Up -> browse(_state.value.path.substringBeforeLast('\\', ""))
            is PcCopyIntent.ToggleFile -> _state.update { state ->
                val selected = if (intent.path in state.selected) state.selected - intent.path
                else state.selected + intent.path
                state.copy(selected = selected, error = null)
            }
            PcCopyIntent.SelectAll -> _state.update { state ->
                val files = state.entries.filter { !it.directory }.map { it.path }.toSet()
                state.copy(selected = if (state.selected.containsAll(files)) emptySet() else files, error = null)
            }
            PcCopyIntent.ChooseDestination -> _state.update {
                it.copy(choosingDestination = true, existingKeys = systems.systems.value.map { system -> system.id }.toSet())
            }
            is PcCopyIntent.PickDestination -> _state.update {
                it.copy(destinationKey = intent.key, choosingDestination = false, error = null)
            }
            PcCopyIntent.DismissDestination -> _state.update { it.copy(choosingDestination = false) }
            PcCopyIntent.StartCopy -> startCopy()
            PcCopyIntent.CancelCopy -> job?.cancel()
            PcCopyIntent.CopyMore -> _state.update {
                it.copy(step = PcStep.Browse, progress = null, selected = emptySet(), copiedCount = 0, error = null)
            }
            PcCopyIntent.RequestFolderAccess -> _effects.trySend(PcCopyEffect.RequestFolderAccess)
            is PcCopyIntent.FolderAccessResult -> folderAccess(intent)
            PcCopyIntent.Back -> back()
            PcCopyIntent.Close -> close()
        }
    }

    private fun savedConnection() = PcCopyState(
        host = saved.host,
        share = saved.share,
        user = saved.user,
        password = saved.password,
    )

    /** Entering the section: straight into the PC folder if still connected, otherwise the landing. */
    private fun open() {
        copiedAnything = false
        val current = _state.value
        if (current.connected) {
            _state.update {
                it.copy(
                    step = PcStep.Browse,
                    choosingDestination = false,
                    editingField = null,
                    progress = null,
                    copiedCount = 0,
                    error = null,
                )
            }
            browse(current.path, refreshing = true)
        } else {
            job?.cancel()
            _state.value = savedConnection()
        }
    }

    /** The PC dropped the session: back to the landing, keeping the saved connection data. */
    private fun connectionLost() {
        disconnect()
        _state.value = savedConnection().copy(error = UiText.res(R.string.pc_copy_error_connection_lost))
    }

    private fun submitField(value: String) = _state.update { state ->
        val text = if (state.editingField == PcField.PASSWORD) value else value.trim()
        val updated = when (state.editingField) {
            PcField.HOST -> state.copy(host = text)
            PcField.SHARE -> state.copy(share = text)
            PcField.USER -> state.copy(user = text)
            PcField.PASSWORD -> state.copy(password = text)
            null -> state
        }
        updated.copy(editingField = null, error = null)
    }

    private fun connect() {
        val current = _state.value
        if (current.busy) return
        if (current.host.isBlank() || current.share.isBlank()) {
            _state.update { it.copy(error = UiText.res(R.string.pc_copy_error_missing_host)) }
            return
        }
        saved = PcConnection(current.host, current.share, current.user, current.password)
        val connection = saved
        viewModelScope.launch { settings.save(connection) }
        job?.cancel()
        _state.update { it.copy(busy = true, error = null) }
        job = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    clientLock.withLock {
                        client.connect(current.host, current.share, current.user, current.password)
                        client.list("")
                    }
                }
            }
            result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            _state.update { state ->
                result.fold(
                    onSuccess = { entries ->
                        state.copy(
                            busy = false,
                            connected = true,
                            step = PcStep.Browse,
                            path = "",
                            entries = entries,
                            selected = emptySet(),
                            destinationKey = guessDestination(current.share),
                        )
                    },
                    onFailure = { state.copy(busy = false, error = describeSmbError(it)) },
                )
            }
        }
    }

    /** [refreshing]: reopening the section, where any failure means the connection is gone. */
    private fun browse(path: String, refreshing: Boolean = false) {
        job?.cancel()
        _state.update { it.copy(busy = true, error = null) }
        job = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { clientLock.withLock { client.list(path) } } }
            result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
            if (result.isFailure && (refreshing || !client.isConnected())) {
                connectionLost()
                return@launch
            }
            _state.update { state ->
                result.fold(
                    onSuccess = { entries ->
                        state.copy(
                            busy = false,
                            path = path,
                            entries = entries,
                            selected = emptySet(),
                            destinationKey = guessDestination(path.substringAfterLast('\\')) ?: state.destinationKey,
                        )
                    },
                    onFailure = { state.copy(busy = false, error = describeSmbError(it)) },
                )
            }
        }
    }

    /** A PC folder called psx, megadrive, "Super Nintendo"… points at its system. */
    private fun guessDestination(folderName: String): String? {
        if (folderName.isBlank()) return null
        val key = folderKey(folderName)
        return knownSystems.firstOrNull { key in it.folderNames }?.key
    }

    private fun startCopy() {
        val current = _state.value
        val files = current.selectedFiles
        if (files.isEmpty()) {
            _state.update { it.copy(error = UiText.res(R.string.pc_copy_error_no_files)) }
            return
        }
        val system = current.destination
        if (system == null) {
            onIntent(PcCopyIntent.ChooseDestination)
            return
        }
        val root = systems.rootFolder.value
        if (root == null) {
            _state.update { it.copy(error = UiText.res(R.string.pc_copy_error_no_rom_folder)) }
            return
        }
        if (!storage.canWrite()) {
            _effects.trySend(PcCopyEffect.RequestStoragePermission)
            _state.update { it.copy(error = UiText.res(R.string.pc_copy_error_storage_permission)) }
            return
        }
        val relative = relativeFolder(root, system.key)
        job?.cancel()
        _state.update {
            it.copy(
                step = PcStep.Copying,
                progress = CopyProgress(0, files.size, files.first().name, 0, files.first().size),
                needsFolderAccess = false,
                error = null,
            )
        }
        job = viewModelScope.launch {
            val target = withContext(Dispatchers.IO) {
                runCatching { folders.open(root, relative, settings.treeUri()) }.getOrNull()
            }
            if (target == null) {
                _state.update { it.copy(step = PcStep.Browse, progress = null, needsFolderAccess = true) }
                return@launch
            }
            var copied = 0
            try {
                for ((index, file) in files.withIndex()) {
                    withContext(Dispatchers.IO) { copyFile(file, target, index, files.size) }
                    copied++
                    copiedAnything = true
                }
                _state.update { it.copy(step = PcStep.Done, progress = null, copiedCount = copied, selected = emptySet()) }
            } catch (cancelled: CancellationException) {
                _state.update {
                    it.copy(
                        step = PcStep.Browse,
                        progress = null,
                        error = if (copied > 0) UiText.plural(R.plurals.pc_copy_cancelled_copied, copied, copied) else UiText.res(R.string.pc_copy_cancelled),
                    )
                }
                throw cancelled
            } catch (problem: Exception) {
                if (!client.isConnected()) {
                    connectionLost()
                    return@launch
                }
                _state.update {
                    it.copy(step = PcStep.Browse, progress = null, error = UiText.res(R.string.pc_copy_error_copy, describeSmbError(problem)))
                }
            }
        }
    }

    /** The system's detected folder if it has one, otherwise a new folder named after it. */
    private fun relativeFolder(root: String, key: String): String =
        systems.systems.value.firstOrNull { it.id == key }?.folder
            ?.let { File(it).relativeToOrNull(File(root))?.path }
            ?.takeIf { it.isNotBlank() && !it.startsWith("..") }
            ?: key

    private suspend fun copyFile(file: RemoteEntry, target: RomFolder, index: Int, count: Int) {
        val context = currentCoroutineContext()
        var copied = 0L
        var published = 0L
        var complete = false
        try {
            target.create(file.name).use { output ->
                clientLock.withLock {
                    client.read(file.path) { input ->
                        val buffer = ByteArray(256 * 1024)
                        var read = input.read(buffer)
                        while (read >= 0) {
                            context.ensureActive()
                            output.write(buffer, 0, read)
                            copied += read
                            val now = SystemClock.elapsedRealtime()
                            if (now - published >= 200) {
                                published = now
                                _state.update {
                                    it.copy(progress = CopyProgress(index, count, file.name, copied, file.size))
                                }
                            }
                            read = input.read(buffer)
                        }
                    }
                }
            }
            complete = true
        } finally {
            // A half-copied ROM would look like a broken game.
            if (!complete) runCatching { target.delete(file.name) }
        }
    }

    private fun folderAccess(result: PcCopyIntent.FolderAccessResult) {
        val uri = result.uri
        if (uri == null) {
            _state.update {
                it.copy(
                    error = UiText.res(
                        if (result.unavailable) R.string.pc_copy_error_no_picker else R.string.pc_copy_error_no_access,
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            try {
                settings.saveTreeUri(uri)
            } catch (_: SecurityException) {
                _state.update { it.copy(error = UiText.res(R.string.pc_copy_error_access_denied)) }
                return@launch
            }
            _state.update { it.copy(needsFolderAccess = false, error = null) }
            startCopy()
        }
    }

    private fun back() {
        val current = _state.value
        when {
            current.choosingDestination -> _state.update { it.copy(choosingDestination = false) }
            current.step == PcStep.Copying -> job?.cancel()
            current.step == PcStep.Done -> close()
            current.step == PcStep.Browse && current.path.isNotEmpty() -> onIntent(PcCopyIntent.Up)
            current.step == PcStep.Connect -> {
                job?.cancel()
                _state.update {
                    it.copy(step = if (it.connected) PcStep.Browse else PcStep.Home, busy = false, error = null)
                }
            }
            else -> close()
        }
    }

    /** Leaves the section but keeps the connection for the next visit. */
    private fun close() {
        job?.cancel()
        _state.update { it.copy(busy = false, choosingDestination = false, editingField = null) }
        _effects.trySend(PcCopyEffect.Closed(copiedAnything))
        copiedAnything = false
    }

    private fun disconnect() {
        viewModelScope.launch(Dispatchers.IO) { clientLock.withLock { client.close() } }
    }

    override fun onCleared() {
        // Closing talks to the network, which is not allowed on the main thread.
        Thread { client.close() }.start()
    }
}
