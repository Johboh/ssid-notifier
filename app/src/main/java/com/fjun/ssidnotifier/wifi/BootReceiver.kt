package com.fjun.ssidnotifier.wifi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.delivery.DeliveryWorker
import com.fjun.ssidnotifier.delivery.SafetyNetWorker
import com.fjun.ssidnotifier.describe
import com.fjun.ssidnotifier.ssidNotifierApp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds

/**
 * Boot and app update: start the Wi-Fi monitor again (both broadcasts allow starting a foreground
 * service from the background) and make sure the safety-net job is scheduled.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val source = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> "Boot"
            Intent.ACTION_MY_PACKAGE_REPLACED -> "App update"
            else -> return
        }
        val container = context.ssidNotifierApp.container
        val pendingResult = goAsync()
        container.appScope.launch {
            try {
                // goAsync() gives about a minute for background broadcasts.
                withTimeout(30.seconds) {
                    container.log.info(LogCategory.WAKEUP, "$source: starting the Wi-Fi monitor")
                    WifiMonitorService.start(context, source)
                    SafetyNetWorker.ensureScheduled(context)
                }
            } catch (e: Exception) {
                container.log.error(LogCategory.WAKEUP, "$source: failed: ${e.describe()}")
                DeliveryWorker.schedule(context, delayMs = 0, fromWorker = false)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
