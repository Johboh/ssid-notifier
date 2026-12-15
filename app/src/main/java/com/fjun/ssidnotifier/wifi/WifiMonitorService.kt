package com.fjun.ssidnotifier.wifi

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Network
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.describe
import com.fjun.ssidnotifier.ssidNotifierApp
import com.fjun.ssidnotifier.system.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * Watches for Wi-Fi connections with an in-process network callback, kept alive as a foreground
 * service.
 *
 * Why not a PendingIntent network callback, which needs no running process: Android releases
 * those 5 seconds after their broadcast has been delivered (ConnectivityService.onSendFinished),
 * so they fire once and then never again. Tested on API 37.
 *
 * Started on boot, on app update, when the app is opened, and by the safety-net job if it has
 * died. START_STICKY makes Android restart it if the process is killed.
 */
class WifiMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitor: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = ssidNotifierApp.container
        // Required after every startForegroundService(), and harmless when already foreground.
        startForeground(
            Notifications.ID_MONITOR,
            container.notifications.monitorNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        if (monitor == null) {
            // A null intent means Android restarted the service after killing the process.
            val source = intent?.getStringExtra(EXTRA_SOURCE) ?: "Android (restart after the process was killed)"
            monitor = scope.launch {
                container.log.info(LogCategory.SYSTEM, "Wi-Fi monitor started by $source")
                watch()
            }
        }
        return START_STICKY
    }

    /** Handles every Wi-Fi network once, as it appears. */
    private suspend fun watch() {
        val container = ssidNotifierApp.container
        val handled = mutableSetOf<Network>()
        container.wifiReader.observeNetworks().collect { networks ->
            handled.retainAll(networks.keys)
            for (network in networks.keys - handled) {
                handled += network
                scope.launch {
                    container.detector.check(SOURCE, network, WIFI_WAIT)
                    container.processor.run(SOURCE)
                }
            }
        }
    }

    override fun onDestroy() {
        val log = ssidNotifierApp.container.log
        ssidNotifierApp.container.appScope.launch { log.warn(LogCategory.SYSTEM, "Wi-Fi monitor stopped") }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val SOURCE = "Wi-Fi monitor"
        private const val EXTRA_SOURCE = "source"
        private val WIFI_WAIT = 20.seconds

        /**
         * Starts the service, or does nothing when it's running. Starting from the background is
         * allowed on boot, after an app update and when the app is exempt from battery
         * optimization; otherwise this fails, which is logged.
         */
        suspend fun start(context: Context, source: String) {
            val intent = Intent(context, WifiMonitorService::class.java).putExtra(EXTRA_SOURCE, source)
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: ForegroundServiceStartNotAllowedException) {
                context.ssidNotifierApp.container.log.error(
                    LogCategory.SYSTEM,
                    "$source could not start the Wi-Fi monitor from the background " +
                        "(is the app exempt from battery optimization?): ${e.describe()}",
                )
            }
        }
    }
}
