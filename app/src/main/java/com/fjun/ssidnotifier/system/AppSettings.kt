package com.fjun.ssidnotifier.system

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The settings of the app itself; what to send, and when, is in the rules. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _updateCheck = MutableStateFlow(prefs.getBoolean(KEY_UPDATE_CHECK, true))

    /** Look for a newer version when the app is opened. Off: only with the button. */
    val updateCheck: StateFlow<Boolean> = _updateCheck.asStateFlow()

    fun setUpdateCheck(on: Boolean) {
        prefs.edit { putBoolean(KEY_UPDATE_CHECK, on) }
        _updateCheck.value = on
    }

    private val _betas = MutableStateFlow(prefs.getBoolean(KEY_BETAS, false))

    /** Get betas too. Off: only the released versions. */
    val betas: StateFlow<Boolean> = _betas.asStateFlow()

    fun setBetas(on: Boolean) {
        prefs.edit { putBoolean(KEY_BETAS, on) }
        _betas.value = on
    }

    private companion object {
        const val KEY_UPDATE_CHECK = "update_check"
        const val KEY_BETAS = "betas"
    }
}
