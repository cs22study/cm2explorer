package com.cs22study.cm2explorer.data

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Installs a global uncaught exception handler that persists crash diagnostics locally
 * so any device-specific error can be inspected directly on next app launch instead of vanishing silently.
 */
object CrashGuard {

    private const val CRASH_FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val report = buildReport(thread, throwable)
                File(appContext.filesDir, CRASH_FILE_NAME).writeText(report, Charsets.UTF_8)
                val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (downloadDir != null && downloadDir.exists() && downloadDir.canWrite()) {
                    File(downloadDir, "cm2explorer_last_crash.txt").writeText(report, Charsets.UTF_8)
                }
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            }
        }
    }

    fun consumeLastCrashReport(context: Context): String? {
        val file = File(context.applicationContext.filesDir, CRASH_FILE_NAME)
        if (!file.exists()) return null
        return runCatching {
            val text = file.readText(Charsets.UTF_8)
            file.delete()
            text.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun buildReport(thread: Thread, throwable: Throwable): String {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return buildString {
            appendLine("=== cm2explorer Crash Report ===")
            appendLine("Time: $time")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine(sw.toString())
        }
    }
}
