package com.fjun.ssidnotifier.wifi

import android.content.Context
import android.net.Network
import android.provider.Settings
import androidx.room.withTransaction
import com.fjun.ssidnotifier.data.AppDatabase
import com.fjun.ssidnotifier.data.Connection
import com.fjun.ssidnotifier.data.Delivery
import com.fjun.ssidnotifier.data.EventLog
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.system.Notifications
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration

/**
 * Turns "a trigger fired" into "this connection needs these requests sent": reads the Wi-Fi
 * network, records the connection once, and queues a delivery for every enabled rule with a
 * matching SSID. Logs one line per call, so the event log shows every time the app was woken.
 */
class ConnectionDetector(
    private val context: Context,
    private val db: AppDatabase,
    private val wifiReader: WifiReader,
    private val log: EventLog,
    private val notifications: Notifications,
) {
    private val mutex = Mutex()

    /**
     * @param source what woke the app, for the log ("Wi-Fi monitor", "Safety-net job", ...).
     * @param network the network the trigger reported, or null to look at the current Wi-Fi.
     */
    suspend fun check(source: String, network: Network?, maxWait: Duration) {
        val reading = wifiReader.read(network, maxWait)
        val reportedNetwork = reading.network
        if (reportedNetwork == null) {
            val detail = if (network != null) "the reported Wi-Fi network is already gone" else "not on Wi-Fi"
            log.info(LogCategory.WAKEUP, "$source: $detail")
            return
        }
        val ssid = reading.ssid
        if (ssid == null) {
            val reason = reading.unknownReason ?: "unknown reason"
            if (db.ruleDao().countEnabled() > 0) {
                log.error(LogCategory.WAKEUP, "$source: on Wi-Fi, but the network name is hidden: $reason")
                notifications.showSsidUnknown(reason)
            } else {
                log.warn(LogCategory.WAKEUP, "$source: on Wi-Fi, but the network name is hidden: $reason")
            }
            return
        }
        notifications.clearSsidUnknown()

        val bootCount = bootCount()
        val networkKey = "$bootCount:${reportedNetwork.networkHandle}"
        mutex.withLock {
            if (db.connectionDao().findByKey(networkKey) != null) {
                log.info(LogCategory.WAKEUP, "$source: \"$ssid\", already handled")
                return
            }
            val now = System.currentTimeMillis()
            val rules = db.ruleDao().enabledForSsid(ssid)
            var superseded = 0
            db.withTransaction {
                val connectionId = db.connectionDao().insert(
                    Connection(
                        networkKey = networkKey,
                        ssid = ssid,
                        bssid = reading.bssid,
                        validated = reading.validated,
                        detectedAt = now,
                        source = source,
                    ),
                )
                for (rule in rules) {
                    val deliveryId = db.deliveryDao().insert(
                        Delivery(
                            connectionId = connectionId,
                            ruleId = rule.id,
                            ruleName = rule.displayName,
                            ssid = ssid,
                            bootCount = bootCount,
                            networkHandle = reportedNetwork.networkHandle,
                            request = rule.request,
                            createdAt = now,
                            nextAttemptAt = now,
                        ),
                    )
                    // Only the latest connection matters to a rule's endpoint: an older request
                    // still waiting for a retry would arrive after this one and undo it.
                    superseded += db.deliveryDao().supersedePending(rule.id, deliveryId, now)
                }
            }
            val validated = if (reading.validated) "" else " (not validated)"
            val matched = when (rules.size) {
                0 -> "no matching rules"
                1 -> "1 rule to send"
                else -> "${rules.size} rules to send"
            }
            val replaced = if (superseded > 0) ", replaced $superseded older pending request(s)" else ""
            log.info(LogCategory.WAKEUP, "$source: connected to \"$ssid\"$validated, $matched$replaced")
        }
    }

    /** Network handles restart after a reboot, so they're only unique together with this. */
    fun bootCount(): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
