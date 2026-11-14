package com.emebesoft.retroemebe.scraper

import android.os.SystemClock
import com.emebesoft.retroemebe.GameSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class ScrapeStatus { Running, Stopping, Finished, Paused, Failed }

/** The current or last scan. [progress] is null while the ROM folder is being read. */
internal data class ScrapeTask(
    val systemId: String,
    val systemName: String,
    val platform: ScraperPlatform,
    val status: ScrapeStatus,
    val progress: ScrapeProgress? = null,
    val error: String? = null,
) {
    val isActive: Boolean get() = status == ScrapeStatus.Running || status == ScrapeStatus.Stopping
}

/**
 * Runs one scan at a time, independent of any screen, so it keeps going when the user
 * goes back to the library. It lives as long as the app process.
 */
internal class ScrapeManager(private val store: ScraperStore) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _task = MutableStateFlow<ScrapeTask?>(null)
    val task: StateFlow<ScrapeTask?> = _task.asStateFlow()
    private var job: Job? = null

    /** Returns false when another scan is still running. */
    fun start(system: GameSystem, platform: ScraperPlatform, retryMissing: Boolean): Boolean {
        if (_task.value?.isActive == true) return false
        _task.value = ScrapeTask(system.id, system.name, platform, ScrapeStatus.Running)
        job = scope.launch {
            var latest: ScrapeProgress? = null
            var published = 0L
            try {
                scrapeConsole(system, platform, store, LibretroScraper(), retryMissing) { progress ->
                    latest = progress
                    // Publishing every game would recompose the UI hundreds of times per second.
                    val now = SystemClock.elapsedRealtime()
                    if (progress.processed == 0 || progress.processed == progress.total || now - published >= 250) {
                        published = now
                        _task.update { it?.copy(progress = progress) }
                    }
                }
                finish(ScrapeStatus.Finished, latest)
            } catch (cancelled: CancellationException) {
                finish(ScrapeStatus.Paused, latest)
                throw cancelled
            } catch (problem: Throwable) {
                finish(ScrapeStatus.Failed, latest, problem.stackTraceToString())
            }
        }
        return true
    }

    fun stop() {
        _task.update { if (it?.status == ScrapeStatus.Running) it.copy(status = ScrapeStatus.Stopping) else it }
        job?.cancel()
    }

    /** Forgets a finished, paused or failed scan of this system. */
    fun clear(systemId: String) {
        _task.update { if (it != null && !it.isActive && it.systemId == systemId) null else it }
    }

    private fun finish(status: ScrapeStatus, progress: ScrapeProgress?, error: String? = null) {
        _task.update { current ->
            current?.let { task ->
                task.copy(
                    status = status,
                    progress = (progress ?: task.progress)?.copy(currentGame = null),
                    error = error,
                )
            }
        }
    }
}
