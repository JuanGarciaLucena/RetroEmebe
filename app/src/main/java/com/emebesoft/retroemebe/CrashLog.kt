package com.emebesoft.retroemebe

import android.content.Context
import java.io.File

private const val crashFileName = "last-crash.txt"

/** Saves the stack trace of any uncaught error so it can be shown the next time the app opens. */
internal fun installCrashLog(context: Context) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    if (previous is CrashLogHandler) return
    val file = File(context.applicationContext.filesDir, crashFileName)
    Thread.setDefaultUncaughtExceptionHandler(CrashLogHandler(file, previous))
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
    private val previous: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, error: Throwable) {
        try {
            file.writeText("Hilo: ${thread.name}\n\n${error.stackTraceToString()}")
        } catch (_: Throwable) {
            // Nothing else can be done while the process is dying.
        }
        previous?.uncaughtException(thread, error)
    }
}
