package com.fjun.ssidnotifier

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import com.fjun.ssidnotifier.data.AppDatabase
import com.fjun.ssidnotifier.data.EventLog
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.delivery.DeliveryProcessor
import com.fjun.ssidnotifier.delivery.HttpSender
import com.fjun.ssidnotifier.system.AppSettings
import com.fjun.ssidnotifier.system.Notifications
import com.fjun.ssidnotifier.system.ProcessExits
import com.fjun.ssidnotifier.update.ApkInstaller
import com.fjun.ssidnotifier.update.GitHubReleases
import com.fjun.ssidnotifier.update.InstalledApp
import com.fjun.ssidnotifier.update.Updates
import com.fjun.ssidnotifier.wifi.ConnectionDetector
import com.fjun.ssidnotifier.wifi.WifiReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SsidNotifierApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifications.createChannels()
        container.appScope.launch {
            try {
                ProcessExits.logNew(this@SsidNotifierApp, container.log)
            } catch (e: Exception) {
                container.log.warn(LogCategory.SYSTEM, "Could not read process exit reasons: ${e.describe()}")
            }
        }
    }
}

/** The app's single instances, created once per process. */
class AppContainer(context: Context) {
    /** For work that must outlive a screen or a receiver's onReceive(). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val db = AppDatabase.build(context)
    val log = EventLog(db.logDao())
    val settings = AppSettings(context)
    val notifications = Notifications(context)
    val wifiReader = WifiReader(context)
    val httpSender = HttpSender()
    val detector = ConnectionDetector(context, db, wifiReader, log, notifications)
    val processor = DeliveryProcessor(context, db, httpSender, log, notifications, detector::bootCount)

    /** Made when the app is first opened: the background work has no use for it. */
    val updates by lazy {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        Updates(
            app = InstalledApp(context.packageName, info.longVersionCode, info.versionName.orEmpty()),
            releases = GitHubReleases(),
            // A debug build is an app of its own, which a release can't replace.
            installer = if (debug) null else ApkInstaller(context),
            scope = appScope,
            log = { log.info(LogCategory.SYSTEM, "Updates: $it") },
            mayLook = { settings.updateCheck.value },
            wantsBeta = { settings.betas.value },
        )
    }
}
