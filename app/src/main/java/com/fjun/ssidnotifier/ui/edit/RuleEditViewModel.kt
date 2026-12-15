package com.fjun.ssidnotifier.ui.edit

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fjun.ssidnotifier.data.LogCategory
import com.fjun.ssidnotifier.delivery.SendResult
import com.fjun.ssidnotifier.msShort
import com.fjun.ssidnotifier.ssidNotifierApp
import com.fjun.ssidnotifier.system.LocalNetwork
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface TestState {
    data object Idle : TestState
    data object Sending : TestState
    data class Done(val result: SendResult) : TestState
}

class RuleEditViewModel(app: Application, private val ruleId: Long) : ViewModel() {
    private val context = app
    private val container = app.ssidNotifierApp.container
    private val ruleDao = container.db.ruleDao()

    val isNew: Boolean get() = ruleId == 0L

    var form by mutableStateOf(RuleForm())
        private set

    /** The form as loaded, to tell whether there are unsaved changes. */
    private var original by mutableStateOf(RuleForm())

    var loaded by mutableStateOf(isNew)
        private set

    /** Errors are shown once the user has tried to save or test. */
    var showErrors by mutableStateOf(false)
        private set

    var testState by mutableStateOf<TestState>(TestState.Idle)
        private set

    val isDirty: Boolean get() = form != original

    /** The current Wi-Fi name, offered as a shortcut for the SSID field. */
    val currentSsid: StateFlow<String?> = container.wifiReader.observeNetworks()
        .map { container.wifiReader.toReading(it).ssid }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var nextHeaderKey = 1_000L

    init {
        if (!isNew) {
            viewModelScope.launch {
                ruleDao.get(ruleId)?.let {
                    form = RuleForm.from(it)
                    original = form
                }
                loaded = true
            }
        }
    }

    fun update(transform: (RuleForm) -> RuleForm) {
        form = transform(form)
    }

    fun addHeader() = update { it.copy(headers = it.headers + HeaderRow(nextHeaderKey++)) }

    fun updateHeader(row: HeaderRow) = update { form ->
        form.copy(headers = form.headers.map { if (it.key == row.key) row else it })
    }

    fun removeHeader(row: HeaderRow) = update { form -> form.copy(headers = form.headers.filter { it.key != row.key }) }

    fun formatJson() {
        RuleForm.formatJson(form.body)?.let { formatted -> update { it.copy(body = formatted) } }
    }

    fun save(onSaved: () -> Unit) {
        showErrors = true
        if (!form.isValid) return
        viewModelScope.launch {
            val rule = form.toRule(ruleId)
            if (isNew) ruleDao.insert(rule) else ruleDao.update(rule)
            container.log.info(
                LogCategory.SYSTEM,
                "Rule \"${rule.displayName}\" ${if (isNew) "added" else "saved"}: " +
                    "${rule.request.method} ${rule.request.url} on \"${rule.ssid}\"",
            )
            original = form
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            ruleDao.get(ruleId)?.let {
                ruleDao.delete(it)
                container.log.info(LogCategory.SYSTEM, "Rule \"${it.displayName}\" deleted")
            }
            onDeleted()
        }
    }

    /** Sends the request as currently filled in, over the default network. */
    fun sendTest() {
        showErrors = true
        if (!form.requestValid) return
        val request = form.toRequest()
        testState = TestState.Sending
        // The app scope, so the result is logged even if the screen is left meanwhile.
        container.appScope.launch {
            val sent = container.httpSender.send(request, network = null)
            val hint = if (sent.success) null else LocalNetwork.failureHint(context, request.url)
            val result = hint?.let { sent.copy(error = (sent.error ?: sent.summary) + " ($it)") } ?: sent
            withContext(Dispatchers.Main) { testState = TestState.Done(result) }
            val message = "Test send ${request.method} ${request.url}: ${result.summary} in ${result.durationMs.msShort()}"
            if (result.success) {
                container.log.info(LogCategory.DELIVERY, message)
            } else {
                container.log.warn(LogCategory.DELIVERY, message)
            }
        }
    }
}
