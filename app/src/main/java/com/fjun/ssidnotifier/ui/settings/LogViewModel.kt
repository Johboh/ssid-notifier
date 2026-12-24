package com.fjun.ssidnotifier.ui.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fjun.ssidnotifier.data.DeliveryWithAttempts
import com.fjun.ssidnotifier.data.LogEvent
import com.fjun.ssidnotifier.data.LogLevel
import com.fjun.ssidnotifier.ssidNotifierApp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

class LogViewModel(app: Application) : ViewModel() {
    private val db = app.ssidNotifierApp.container.db

    val deliveries: StateFlow<List<DeliveryWithAttempts>?> = db.deliveryDao().observeRecent(limit = 300)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _problemsOnly = MutableStateFlow(false)
    val problemsOnly: StateFlow<Boolean> = _problemsOnly.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val events: StateFlow<List<LogEvent>?> = _problemsOnly
        .flatMapLatest { problemsOnly ->
            val levels = if (problemsOnly) listOf(LogLevel.WARN, LogLevel.ERROR) else LogLevel.entries
            db.logDao().observe(levels, limit = 2_000)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setProblemsOnly(value: Boolean) {
        _problemsOnly.value = value
    }
}
