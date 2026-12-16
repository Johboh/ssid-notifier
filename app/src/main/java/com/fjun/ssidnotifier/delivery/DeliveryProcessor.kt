package com.fjun.ssidnotifier.delivery

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.fjun.ssidnotifier.data.AppDatabase
import com.fjun.ssidnotifier.data.Attempt
import com.fjun.ssidnotifier.data.Delivery
import com.fjun.ssidnotifier.data.DeliveryStatus
import com.fjun.ssidnotifier.data.EventLog
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.msShort
import com.fjun.ssidnotifier.short
import com.fjun.ssidnotifier.system.Notifications
import com.fjun.ssidnotifier.system.LocalNetwork
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.days

/**
 * Sends the deliveries that are due, records every attempt, and schedules [DeliveryWorker] for
 * the next retry. Every trigger (Wi-Fi monitor, retry job, safety-net job, app start) goes
 * through [run], and a mutex makes sure only one of them sends at a time.
 */
class DeliveryProcessor(
    private val context: Context,
    private val db: AppDatabase,
    private val sender: HttpSender,
    private val log: EventLog,
    private val notifications: Notifications,
    private val bootCount: () -> Int,
) {
    private val mutex = Mutex()
    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)

    /**
     * @param trigger what started this run, recorded with each attempt.
     * @param deadline wall-clock time by which this run must be done; a send only starts when
     *   it can finish before then.
     * @param fromWorker true when called from [DeliveryWorker] itself (see [DeliveryWorker.schedule]).
     */
    suspend fun run(trigger: String, deadline: Long = Long.MAX_VALUE, fromWorker: Boolean = false) {
        mutex.withLock {
            val due = db.deliveryDao().due(System.currentTimeMillis())
            for ((index, delivery) in due.withIndex()) {
                if (deadline - System.currentTimeMillis() < HttpSender.CALL_TIMEOUT_MS + MARGIN_MS) {
                    log.info(
                        LogCategory.DELIVERY,
                        "$trigger: out of time, ${due.size - index} request(s) left for the retry job",
                    )
                    break
                }
                // It may have been superseded since the list was read.
                val current = db.deliveryDao().get(delivery.id)
                if (current?.status == DeliveryStatus.PENDING) attempt(current, trigger)
            }
            scheduleNext(fromWorker)
        }
    }

    private suspend fun attempt(delivery: Delivery, trigger: String) {
        var (network, route) = route(delivery)
        val startedAt = System.currentTimeMillis()
        var result = sender.send(delivery.request, network)
        if (network != null && HttpSender.isBindRefused(result.error)) {
            // Android refused to let the app use the Wi-Fi network directly. Send over the
            // default network instead, in the same attempt, rather than failing every retry.
            log.warn(
                LogCategory.DELIVERY,
                "$trigger: Android refused to send over the Wi-Fi network directly (${result.error}); " +
                    "sending over the default network instead",
            )
            route = "default network (Wi-Fi refused)"
            result = sender.send(delivery.request, null)
        }
        val error = result.error?.let { error ->
            LocalNetwork.failureHint(context, delivery.request.url)?.let { "$error ($it)" } ?: error
        }
        db.deliveryDao().insertAttempt(
            Attempt(
                deliveryId = delivery.id,
                startedAt = startedAt,
                durationMs = result.durationMs,
                httpCode = result.httpCode,
                error = error,
                responseSnippet = result.responseSnippet,
                route = route,
                trigger = trigger,
            ),
        )

        val now = System.currentTimeMillis()
        val attempts = delivery.attemptCount + 1
        val what = "\"${delivery.ruleName}\" for \"${delivery.ssid}\""
        val attemptText = if (attempts > 1) ", attempt $attempts" else ""
        if (result.success) {
            db.deliveryDao().update(
                delivery.copy(
                    status = DeliveryStatus.SENT,
                    attemptCount = attempts,
                    lastError = null,
                    finishedAt = now,
                ),
            )
            log.info(
                LogCategory.DELIVERY,
                "$trigger: sent $what: ${result.summary} via $route in ${result.durationMs.msShort()}$attemptText",
            )
            return
        }

        val summary = error ?: result.summary
        val next = RetryPolicy.nextAttemptAt(delivery.createdAt, attempts, now)
        if (next == null) {
            db.deliveryDao().update(
                delivery.copy(
                    status = DeliveryStatus.FAILED,
                    attemptCount = attempts,
                    lastError = summary,
                    finishedAt = now,
                ),
            )
            log.error(
                LogCategory.DELIVERY,
                "$trigger: gave up on $what after $attempts attempts over " +
                    "${RetryPolicy.giveUpAfter.short()}: $summary",
            )
            notifications.showDeliveryFailed(delivery, summary)
        } else {
            db.deliveryDao().update(
                delivery.copy(attemptCount = attempts, nextAttemptAt = next, lastError = summary),
            )
            log.warn(
                LogCategory.DELIVERY,
                "$trigger: failed to send $what via $route$attemptText: $summary. " +
                    "Retrying in ${(next - now).msShort()}",
            )
        }
    }

    /**
     * The connection's Wi-Fi network while it's still connected, so the request doesn't go out
     * over mobile data. Otherwise the default network.
     *
     * When a VPN is active, always the VPN (the default network): the endpoint may only be
     * reachable through it, and a VPN that doesn't allow bypassing makes Android refuse sockets
     * bound to the Wi-Fi network (EPERM). A VPN running over the Wi-Fi still uses the Wi-Fi.
     */
    private fun route(delivery: Delivery): Pair<Network?, String> {
        val active = connectivityManager.activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        if (active?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return null to "VPN"
        val handle = delivery.networkHandle
        if (handle != null && delivery.bootCount == bootCount()) {
            val network = runCatching { Network.fromNetworkHandle(handle) }.getOrNull()
            val capabilities = network?.let { connectivityManager.getNetworkCapabilities(it) }
            if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                return network to "Wi-Fi"
            }
        }
        return null to "default network"
    }

    private suspend fun scheduleNext(fromWorker: Boolean) {
        val next = db.deliveryDao().nextAttemptAt() ?: return
        val delayMs = (next - System.currentTimeMillis()).coerceAtLeast(0)
        DeliveryWorker.schedule(context, delayMs, fromWorker)
    }

    /** Removes old history: events after 7 days, sends and connections after 30. */
    suspend fun prune() {
        val now = System.currentTimeMillis()
        db.logDao().deleteOlderThan(now - 7.days.inWholeMilliseconds)
        db.deliveryDao().deleteFinishedOlderThan(now - 30.days.inWholeMilliseconds)
        db.connectionDao().deleteOlderThan(now - 30.days.inWholeMilliseconds)
    }

    private companion object {
        const val MARGIN_MS = 2_000L
    }
}
