package com.fjun.ssidnotifier.system

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import androidx.core.content.edit
import com.fjun.ssidnotifier.data.EventLog
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.data.LogLevel

/**
 * Logs why earlier app processes ended, so a force stop, crash or hibernation shows up in the
 * event log at the time it happened. Runs at each process start.
 */
object ProcessExits {
    private const val PREFS = "process_exits"
    private const val KEY_LAST_SEEN = "last_seen_timestamp"

    suspend fun logNew(context: Context, log: EventLog) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastSeen = prefs.getLong(KEY_LAST_SEEN, 0)
        val exits = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 20)
            .filter { it.timestamp > lastSeen }
            .sortedBy { it.timestamp }
        for (exit in exits) {
            val (level, reason) = describe(exit)
            if (level == null) continue
            val description = exit.description?.let { " ($it)" } ?: ""
            log.write(level, LogCategory.SYSTEM, "App process ended: $reason$description", exit.timestamp)
        }
        exits.lastOrNull()?.let { prefs.edit { putLong(KEY_LAST_SEEN, it.timestamp) } }
    }

    /** Null level for routine exits that aren't worth logging. */
    private fun describe(exit: ApplicationExitInfo): Pair<LogLevel?, String> = when (exit.reason) {
        ApplicationExitInfo.REASON_USER_REQUESTED ->
            LogLevel.WARN to "force stopped (by the user, an app update or hibernation); the Wi-Fi monitor and jobs stay stopped until the app is opened"
        ApplicationExitInfo.REASON_USER_STOPPED -> LogLevel.WARN to "stopped by the user"
        ApplicationExitInfo.REASON_CRASH -> LogLevel.ERROR to "crashed"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> LogLevel.ERROR to "crashed (native)"
        ApplicationExitInfo.REASON_ANR -> LogLevel.ERROR to "not responding (ANR)"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> LogLevel.WARN to "killed for using too many resources"
        ApplicationExitInfo.REASON_FREEZER -> LogLevel.WARN to "killed while frozen"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> LogLevel.INFO to "restarted after a permission change"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> LogLevel.INFO to "a dependency died"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> LogLevel.ERROR to "failed to start"
        // Low memory and cached-process kills are routine: the next trigger starts a new process.
        else -> null to ""
    }
}
