package com.fjun.ssidnotifier.delivery

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.fjun.ssidnotifier.data.EventLog
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.ssidNotifierApp
import com.fjun.ssidnotifier.wifi.WifiMonitorService
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Retries failed requests. Needs a network, so it also runs when a network comes back. */
class DeliveryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.ssidNotifierApp.container
        return try {
            val deadline = System.currentTimeMillis() + 8.minutes.inWholeMilliseconds
            container.processor.run(NAME_FOR_LOG, deadline, fromWorker = true)
            Result.success()
        } catch (e: CancellationException) {
            logStop(container.log, NAME_FOR_LOG, stopReason)
            throw e
        }
    }

    companion object {
        private const val UNIQUE_NAME = "delivery-retry"
        private const val NAME_FOR_LOG = "Retry job"

        /**
         * Schedules the next run in [delayMs]. From outside the worker, the pending run is
         * replaced so that the new delay counts. From inside a running worker, replacing would
         * cancel the worker itself, so the next run is appended after it instead.
         */
        fun schedule(context: Context, delayMs: Long, fromWorker: Boolean) {
            val request = OneTimeWorkRequestBuilder<DeliveryWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .build()
            val policy = if (fromWorker) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, policy, request)
        }
    }
}

/**
 * Runs every 15 minutes whatever the network state: restarts the Wi-Fi monitor if it died,
 * catches a connection the monitor missed, sends anything overdue and prunes old history.
 * Doubles as a heartbeat in the event log.
 */
class SafetyNetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.ssidNotifierApp.container
        return try {
            // Does nothing when the monitor is running; restarts it if it died.
            WifiMonitorService.start(applicationContext, NAME_FOR_LOG)
            container.detector.check(NAME_FOR_LOG, network = null, maxWait = 10.seconds)
            val deadline = System.currentTimeMillis() + 5.minutes.inWholeMilliseconds
            container.processor.run(NAME_FOR_LOG, deadline)
            container.processor.prune()
            Result.success()
        } catch (e: CancellationException) {
            logStop(container.log, NAME_FOR_LOG, stopReason)
            throw e
        }
    }

    companion object {
        private const val UNIQUE_NAME = "safety-net"
        private const val NAME_FOR_LOG = "Safety-net job"

        /**
         * KEEP leaves an existing schedule alone: replacing a periodic job would reset its timer,
         * and calling this often would then keep pushing the next run into the future.
         */
        fun ensureScheduled(context: Context) {
            val request = PeriodicWorkRequestBuilder<SafetyNetWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/** Records why the system stopped a job, unless the app cancelled it itself. */
private suspend fun logStop(log: EventLog, name: String, stopReason: Int) {
    if (stopReason == WorkInfo.STOP_REASON_CANCELLED_BY_APP) return
    log.warn(LogCategory.SYSTEM, "$name was stopped by the system: ${stopReasonName(stopReason)}")
}

private fun stopReasonName(reason: Int): String = when (reason) {
    WorkInfo.STOP_REASON_PREEMPT -> "preempted by another job"
    WorkInfo.STOP_REASON_TIMEOUT -> "ran too long"
    WorkInfo.STOP_REASON_DEVICE_STATE -> "device state (e.g. Doze)"
    WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> "network lost"
    WorkInfo.STOP_REASON_CONSTRAINT_BATTERY_NOT_LOW -> "battery low"
    WorkInfo.STOP_REASON_CONSTRAINT_CHARGING -> "not charging"
    WorkInfo.STOP_REASON_CONSTRAINT_DEVICE_IDLE -> "device no longer idle"
    WorkInfo.STOP_REASON_CONSTRAINT_STORAGE_NOT_LOW -> "storage low"
    WorkInfo.STOP_REASON_QUOTA -> "out of job quota"
    WorkInfo.STOP_REASON_BACKGROUND_RESTRICTION -> "background restricted"
    WorkInfo.STOP_REASON_APP_STANDBY -> "app standby bucket"
    WorkInfo.STOP_REASON_USER -> "stopped by the user"
    WorkInfo.STOP_REASON_SYSTEM_PROCESSING -> "system processing"
    WorkInfo.STOP_REASON_ESTIMATED_APP_LAUNCH_TIME_CHANGED -> "app launch prediction changed"
    else -> "reason $reason"
}
