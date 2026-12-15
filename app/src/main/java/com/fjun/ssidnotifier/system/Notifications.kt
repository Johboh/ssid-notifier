package com.fjun.ssidnotifier.system

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fjun.ssidnotifier.R
import com.fjun.ssidnotifier.data.Delivery
import com.fjun.ssidnotifier.ui.MainActivity

/** Problems the user should know about even without opening the app. */
class Notifications(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val problems = NotificationChannel(
            CHANNEL_PROBLEMS,
            "Problems",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "A request could not be sent, or the Wi-Fi name could not be read" }
        val monitor = NotificationChannel(
            CHANNEL_MONITOR,
            "Wi-Fi monitor",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "Shown while the app watches for Wi-Fi connections. Can be hidden; the monitor keeps running."
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(problems, monitor))
    }

    /** The foreground service's notification. */
    fun monitorNotification(): Notification =
        NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Watching for Wi-Fi connections")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()

    fun showDeliveryFailed(delivery: Delivery, error: String) {
        notify(
            id = ID_DELIVERY_BASE + (delivery.id % 10_000).toInt(),
            title = "Could not send \"${delivery.ruleName}\"",
            text = "Gave up after ${delivery.attemptCount + 1} attempts: $error",
        )
    }

    fun showSsidUnknown(reason: String) {
        notify(
            id = ID_SSID_UNKNOWN,
            title = "Can't read the Wi-Fi name",
            text = "Connected to Wi-Fi, but $reason. Nothing was sent.",
        )
    }

    fun clearSsidUnknown() = manager.cancel(ID_SSID_UNKNOWN)

    @SuppressLint("MissingPermission") // Checked by areNotificationsEnabled().
    private fun notify(id: Int, title: String, text: String) {
        if (!manager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_PROBLEMS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ID_MONITOR = 2
        private const val CHANNEL_PROBLEMS = "problems"
        private const val CHANNEL_MONITOR = "monitor"
        private const val ID_SSID_UNKNOWN = 1
        private const val ID_DELIVERY_BASE = 1000
    }
}
