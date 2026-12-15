package com.fjun.ssidnotifier.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import androidx.concurrent.futures.await
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants

/** Everything outside the app that decides whether it can work in the background. */
data class SystemStatus(
    val fineLocation: Boolean,
    val backgroundLocation: Boolean,
    val locationEnabled: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    /** Android pauses ("hibernates") apps that aren't opened for months, killing all triggers. */
    val hibernationEnabled: Boolean,
    val notifications: Boolean,
    /** Null before Android 17, which is when the permission was added. */
    val localNetwork: Boolean?,
) {
    /** Missing something that stops the app from reading the network name in the background. */
    val canReadSsidInBackground: Boolean get() = fineLocation && backgroundLocation && locationEnabled

    companion object {
        suspend fun read(context: Context): SystemStatus = SystemStatus(
            fineLocation = granted(context, Manifest.permission.ACCESS_FINE_LOCATION),
            backgroundLocation = granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION),
            locationEnabled = locationEnabled(context),
            ignoringBatteryOptimizations = context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName),
            hibernationEnabled = hibernationEnabled(context),
            notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            localNetwork = localNetworkGranted(context),
        )

        /** Why Android is hiding the Wi-Fi name from the app, as best as can be told. */
        fun ssidUnknownReason(context: Context): String = when {
            !granted(context, Manifest.permission.ACCESS_FINE_LOCATION) ->
                "location permission is not granted"
            !granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ->
                "location access is not set to \"Allow all the time\""
            !locationEnabled(context) -> "location is turned off"
            else -> "Android did not report it"
        }

        fun localNetworkGranted(context: Context): Boolean? =
            if (Build.VERSION.SDK_INT >= 37) {
                granted(context, Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                null
            }

        private fun granted(context: Context, permission: String): Boolean =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        private fun locationEnabled(context: Context): Boolean =
            context.getSystemService(LocationManager::class.java).isLocationEnabled

        private suspend fun hibernationEnabled(context: Context): Boolean =
            when (PackageManagerCompat.getUnusedAppRestrictionsStatus(context).await()) {
                UnusedAppRestrictionsConstants.API_30_BACKPORT,
                UnusedAppRestrictionsConstants.API_30,
                UnusedAppRestrictionsConstants.API_31,
                -> true

                else -> false
            }
    }
}
