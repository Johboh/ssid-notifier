package com.fjun.ssidnotifier.data

import android.util.Log
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * The event log shown in the app (and mirrored to Logcat). Writes are not cancellable, so an
 * entry is kept even when the work that logs it is being stopped.
 */
class EventLog(private val dao: LogDao) {

    suspend fun info(category: LogCategory, message: String, time: Long = System.currentTimeMillis()) =
        write(LogLevel.INFO, category, message, time)

    suspend fun warn(category: LogCategory, message: String, time: Long = System.currentTimeMillis()) =
        write(LogLevel.WARN, category, message, time)

    suspend fun error(category: LogCategory, message: String, time: Long = System.currentTimeMillis()) =
        write(LogLevel.ERROR, category, message, time)

    suspend fun write(level: LogLevel, category: LogCategory, message: String, time: Long) {
        val priority = when (level) {
            LogLevel.INFO -> Log.INFO
            LogLevel.WARN -> Log.WARN
            LogLevel.ERROR -> Log.ERROR
        }
        Log.println(priority, TAG, "[$category] $message")
        withContext(NonCancellable) {
            dao.insert(LogEvent(time = time, level = level, category = category, message = message))
        }
    }

    private companion object {
        const val TAG = "SsidNotifier"
    }
}
