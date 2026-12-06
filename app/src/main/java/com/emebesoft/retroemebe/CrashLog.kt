package com.emebesoft.retroemebe

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import java.io.File

private const val crashFileName = "last-crash.txt"

/** Saves the stack trace of any uncaught error so it can be shown the next time the app opens. */
internal fun installCrashLog(context: Context) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    if (previous is CrashLogHandler) return
    val file = File(context.applicationContext.filesDir, crashFileName)
    // Read now: when the app crashes there may be no safe way to read resources.
    val threadLabel = context.getString(R.string.crash_thread)
    Thread.setDefaultUncaughtExceptionHandler(CrashLogHandler(file, threadLabel, previous))
}

/** The last crash, shown once: [take] also forgets it. An interface so ViewModel tests can use a fake. */
internal fun interface LastCrash {
    fun take(): String?
}

/** [LastCrash] saved by [installCrashLog] in the app's files. */
internal class LastCrashFile @Inject constructor(@ApplicationContext private val context: Context) : LastCrash {
    override fun take(): String? = takeLastCrash(context)
}

internal fun takeLastCrash(context: Context): String? {
    val file = File(context.filesDir, crashFileName)
    if (!file.isFile) return null
    return try {
        file.readText().ifBlank { null }
    } catch (_: Exception) {
        null
    } finally {
        file.delete()
    }
}

private class CrashLogHandler(
    private val file: File,
    /** "Hilo: %1$s", from strings.xml. */
    private val threadLabel: String,
    private val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, error: Throwable) {
        try {
            file.writeText(threadLabel.format(thread.name) + "\n\n" + error.stackTraceToString())
        } catch (_: Throwable) {
            // Nothing else can be done while the process is dying.
        }
        previous?.uncaughtException(thread, error)
    }
}
