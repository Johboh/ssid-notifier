package com.fjun.ssidnotifier.ui.home

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fjun.ssidnotifier.data.Connection
import com.fjun.ssidnotifier.data.Delivery
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.data.Rule
import com.fjun.ssidnotifier.delivery.SafetyNetWorker
import com.fjun.ssidnotifier.describe
import com.fjun.ssidnotifier.ssidNotifierApp
import com.fjun.ssidnotifier.system.SystemStatus
import com.fjun.ssidnotifier.wifi.WifiReading
import com.fjun.ssidnotifier.wifi.WifiMonitorService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.days

class HomeViewModel(private val app: Application) : ViewModel() {
    private val container = app.ssidNotifierApp.container
    private val db = container.db

    val rules: StateFlow<List<Rule>?> = db.ruleDao().observeAll().stateIn(null)

    /** The current Wi-Fi, live. Null until known. */
    val wifi: StateFlow<WifiReading?> = channelFlow {
        var received = false
        // Android reports a connected network right away; silence means no Wi-Fi.
        launch {
            delay(1_500)
            if (!received) send(WifiReading.NotConnected)
        }
        container.wifiReader.observeNetworks().collect { networks ->
            received = true
            send(container.wifiReader.toReading(networks))
        }
    }.stateIn(null)

    val latestConnection: StateFlow<Connection?> = db.connectionDao().observeLatest().stateIn(null)
    val latestDelivery: StateFlow<Delivery?> = db.deliveryDao().observeLatest().stateIn(null)
    val pendingCount: StateFlow<Int> = db.deliveryDao().observePendingCount().stateIn(0)
    val failedCount: StateFlow<Int> = db.deliveryDao()
        .observeFailedCount(System.currentTimeMillis() - 7.days.inWholeMilliseconds)
        .stateIn(0)

    private val _status = MutableStateFlow<SystemStatus?>(null)
    val status: StateFlow<SystemStatus?> = _status.asStateFlow()

    init {
        // Opening the app restarts everything that a force stop (or hibernation) cancelled.
        container.appScope.launch {
            try {
                WifiMonitorService.start(app, "App opened")
                SafetyNetWorker.ensureScheduled(app)
            } catch (e: Exception) {
                container.log.error(LogCategory.SYSTEM, "Could not start the Wi-Fi monitor: ${e.describe()}")
            }
            container.processor.run("App opened")
        }
    }

    fun refreshStatus() {
        viewModelScope.launch { _status.value = SystemStatus.read(app) }
    }

    fun setEnabled(rule: Rule, enabled: Boolean) {
        viewModelScope.launch {
            db.ruleDao().setEnabled(rule.id, enabled)
            container.log.info(
                LogCategory.SYSTEM,
                "Rule \"${rule.displayName}\" ${if (enabled) "enabled" else "disabled"}",
            )
        }
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.stateIn(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
}
