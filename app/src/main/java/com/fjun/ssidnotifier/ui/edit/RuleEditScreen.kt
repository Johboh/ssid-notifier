package com.fjun.ssidnotifier.ui.edit

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fjun.ssidnotifier.data.BodyType
import com.fjun.ssidnotifier.data.HttpMethod
import com.fjun.ssidnotifier.msShort
import com.fjun.ssidnotifier.ui.SectionTitle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuleEditScreen(ruleId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    val viewModel = viewModel { RuleEditViewModel(context.applicationContext as Application, ruleId) }
    val form = viewModel.form
    val currentSsid by viewModel.currentSsid.collectAsStateWithLifecycle()
    var confirmDiscard by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun back() = if (viewModel.isDirty) confirmDiscard = true else onDone()
    BackHandler(enabled = viewModel.isDirty) { confirmDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isNew) "New rule" else "Edit rule") },
                navigationIcon = {
                    IconButton(onClick = ::back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!viewModel.isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                    TextButton(onClick = { viewModel.save(onDone) }) { Text("Save") }
                },
            )
        },
    ) { padding ->
        if (!viewModel.loaded) return@Scaffold
        val showErrors = viewModel.showErrors
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle("When connecting to")
            OutlinedTextField(
                value = form.ssid,
                onValueChange = { value -> viewModel.update { it.copy(ssid = value) } },
                label = { Text("Wi-Fi name (SSID)") },
                singleLine = true,
                isError = showErrors && form.ssidError != null,
                supportingText = {
                    Text(if (showErrors) form.ssidError ?: "Exact name, case sensitive" else "Exact name, case sensitive")
                },
                modifier = Modifier.fillMaxWidth(),
            )
            currentSsid?.takeIf { it != form.ssid }?.let { ssid ->
                AssistChip(
                    onClick = { viewModel.update { it.copy(ssid = ssid) } },
                    label = { Text("Use current Wi-Fi: \"$ssid\"") },
                )
            }
            OutlinedTextField(
                value = form.name,
                onValueChange = { value -> viewModel.update { it.copy(name = value) } },
                label = { Text("Rule name (optional)") },
                singleLine = true,
                supportingText = { Text("Shown in the log. Defaults to the Wi-Fi name.") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Enabled", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(checked = form.enabled, onCheckedChange = { value -> viewModel.update { it.copy(enabled = value) } })
            }

            SectionTitle("Send")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                MethodPicker(form.method) { method -> viewModel.update { it.copy(method = method) } }
                OutlinedTextField(
                    value = form.url,
                    onValueChange = { value -> viewModel.update { it.copy(url = value) } },
                    label = { Text("URL") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = showErrors && form.urlError != null,
                    supportingText = when {
                        showErrors && form.urlError != null -> ({ Text(form.urlError!!) })
                        form.isCleartext -> ({ Text("Plain HTTP: the request, including headers, is not encrypted") })
                        else -> null
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            SectionTitle("Headers")
            for (row in form.headers) {
                HeaderEditor(
                    row = row,
                    error = if (showErrors) form.headerError(row) else null,
                    onChange = viewModel::updateHeader,
                    onRemove = { viewModel.removeHeader(row) },
                )
            }
            OutlinedButton(onClick = viewModel::addHeader) {
                Icon(Icons.Default.Add, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Add header")
            }

            if (form.method.allowsBody) {
                SectionTitle("Body")
                BodyEditor(form, showErrors, viewModel)
            }

            SectionTitle("Test")
            Text(
                "Sends the request as filled in above, now, over the current network.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = viewModel::sendTest, enabled = viewModel.testState != TestState.Sending) {
                Text("Send test")
            }
            TestResult(viewModel.testState)
            Spacer(Modifier.size(24.dp))
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            confirmButton = { TextButton(onClick = onDone) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this rule?") },
            text = { Text("Its send history stays in the log.") },
            confirmButton = { TextButton(onClick = { viewModel.delete(onDone) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MethodPicker(method: HttpMethod, onSelect: (HttpMethod) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.padding(top = 8.dp)) {
        OutlinedButton(onClick = { expanded = true }) {
            Text(method.name)
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose method")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in HttpMethod.entries) {
                DropdownMenuItem(
                    text = { Text(option.name) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun HeaderEditor(row: HeaderRow, error: String?, onChange: (HeaderRow) -> Unit, onRemove: () -> Unit) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = row.name,
                onValueChange = { onChange(row.copy(name = it)) },
                label = { Text("Name") },
                singleLine = true,
                isError = error != null,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = row.value,
                onValueChange = { onChange(row.copy(value = it)) },
                label = { Text("Value") },
                singleLine = true,
                isError = error != null,
                modifier = Modifier.weight(1.4f),
            )
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = "Remove header")
            }
        }
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BodyEditor(form: RuleForm, showErrors: Boolean, viewModel: RuleEditViewModel) {
    val types = listOf(BodyType.NONE to "None", BodyType.TEXT to "Plain text", BodyType.JSON to "JSON")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        types.forEachIndexed { index, (type, label) ->
            SegmentedButton(
                selected = form.bodyType == type,
                onClick = { viewModel.update { it.copy(bodyType = type) } },
                shape = SegmentedButtonDefaults.itemShape(index, types.size),
            ) { Text(label) }
        }
    }
    if (form.bodyType == BodyType.NONE) return
    val error = if (showErrors) form.bodyError else null
    val contentType = when {
        form.hasCustomContentType -> "Sent with your Content-Type header."
        form.bodyType == BodyType.JSON -> "Sent as application/json, unless you add a Content-Type header."
        else -> "Sent as text/plain, unless you add a Content-Type header."
    }
    OutlinedTextField(
        value = form.body,
        onValueChange = { value -> viewModel.update { it.copy(body = value) } },
        label = { Text(if (form.bodyType == BodyType.JSON) "JSON" else "Text") },
        minLines = 4,
        textStyle = TextStyle(fontFamily = FontFamily.Monospace),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        isError = error != null,
        supportingText = { Text(error ?: contentType) },
        modifier = Modifier.fillMaxWidth(),
    )
    if (form.bodyType == BodyType.JSON) {
        TextButton(onClick = viewModel::formatJson, enabled = RuleForm.jsonError(form.body) == null) {
            Text("Format JSON")
        }
    }
}

@Composable
private fun TestResult(state: TestState) {
    when (state) {
        TestState.Idle -> Unit
        TestState.Sending -> CircularProgressIndicator(Modifier.size(32.dp))
        is TestState.Done -> {
            val result = state.result
            val colors = if (result.success) {
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            } else {
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Card(Modifier.fillMaxWidth(), colors = colors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val headline = result.httpCode?.let { "HTTP $it" } ?: "Failed"
                    Text("$headline in ${result.durationMs.msShort()}", style = MaterialTheme.typography.titleMedium)
                    result.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    result.responseSnippet?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}
