package com.patronhubdevs.securephone.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.patronhubdevs.securephone.BuildConfig
import com.patronhubdevs.securephone.core.common.log.LogSink
import com.patronhubdevs.securephone.core.common.log.SafeLog
import java.io.File

/**
 * DEBUG builds only (the release variant of this file is a no-op).
 *  - [install]: forwards already-redacted SafeLog messages to logcat.
 *  - [installEarly]: on-device crash reporter for testing WITHOUT adb. It stores the stack trace in the app's
 *    private files dir and opens [CrashReportActivity] (separate ":crash" process) so you can copy/share it.
 *    Nothing leaves the device unless YOU tap Share. Exception messages are NOT redacted here, so review before sharing.
 */
object DebugLogging {
    const val CRASH_FILE = "last_crash.txt"
    const val EXTRA_TRACE = "trace"

    fun install() {
        SafeLog.sink = LogSink { level, tag, message ->
            when (level) { SafeLog.Level.DEBUG -> Log.d(tag, message); SafeLog.Level.WARN -> Log.w(tag, message); SafeLog.Level.ERROR -> Log.e(tag, message) }
        }
    }

    /** True inside the crash-report UI process: the app must not run Hilt/lock setup there. */
    fun isCrashProcess(): Boolean = processName().endsWith(":crash")

    /** Call from Application.attachBaseContext: runs before content providers and Application.onCreate. */
    fun installEarly(base: Context) {
        if (isCrashProcess()) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val report = buildString {
                    appendLine("Secure Phone ${BuildConfig.VERSION_NAME} (debug) crash report")
                    appendLine("time: ${java.util.Date()}")
                    appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("thread: ${thread.name}")
                    appendLine()
                    append(Log.getStackTraceString(error))
                }
                File(base.filesDir, CRASH_FILE).writeText(report)
                base.startActivity(Intent(base, CrashReportActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra(EXTRA_TRACE, report.take(60_000)))
            } catch (ignored: Throwable) { /* never let the reporter hide the original crash */ }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun processName(): String =
        if (Build.VERSION.SDK_INT >= 28) Application.getProcessName()
        else try { File("/proc/self/cmdline").readText().trim('\u0000') } catch (e: Exception) { "" }
}
