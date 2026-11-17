package com.patronhubdevs.securephone.core.common.log

/** Masks anything that could be a phone number, PIN, key or token before it reaches any log sink. */
object Redactor {
    private val digitRun = Regex("[+*#]?\\d[\\d\\s().*#-]{1,}\\d")
    private val hexBlob = Regex("\\b[0-9a-fA-F]{16,}\\b")
    private val base64Blob = Regex("[A-Za-z0-9+/_-]{24,}={0,2}")

    fun redact(text: String): String =
        base64Blob.replace(hexBlob.replace(digitRun.replace(text, "[num]"), "[hex]"), "[blob]")
}

fun interface LogSink { fun log(level: SafeLog.Level, tag: String, message: String) }

/**
 * The ONLY sanctioned logging entry point. Call sites must pass static messages; messages are additionally
 * redacted. Throwables are never logged with messages or stack traces (class name only).
 * Release builds install no sink, so nothing is logged.
 */
object SafeLog {
    enum class Level { DEBUG, WARN, ERROR }
    @Volatile var sink: LogSink? = null

    fun d(tag: String, message: String) = emit(Level.DEBUG, tag, message)
    fun w(tag: String, message: String) = emit(Level.WARN, tag, message)
    fun e(tag: String, message: String, t: Throwable? = null) =
        emit(Level.ERROR, tag, if (t == null) message else "$message (${t.javaClass.simpleName})")

    private fun emit(level: Level, tag: String, message: String) {
        sink?.log(level, tag, Redactor.redact(message))
    }
}
