package com.fjun.ssidnotifier.ui.home

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fjun.ssidnotifier.data.BodyType
import com.fjun.ssidnotifier.data.Connection
import com.fjun.ssidnotifier.data.Delivery
import com.fjun.ssidnotifier.data.DeliveryStatus
import com.fjun.ssidnotifier.data.Rule
import com.fjun.ssidnotifier.system.LocalNetwork
import com.fjun.ssidnotifier.system.SystemStatus
import com.fjun.ssidnotifier.ui.Formats
import com.fjun.ssidnotifier.ui.SectionTitle
import com.fjun.ssidnotifier.ui.WarningCard
import com.fjun.ssidnotifier.wifi.WifiReading

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddRule: () -> Unit,
    onEditRule: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel = viewModel { HomeViewModel(context.applicationContext as android.app.Application) }
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val wifi by viewModel.wifi.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val latestConnection by viewModel.latestConnection.collectAsStateWithLifecycle()
    val latestDelivery by viewModel.latestDelivery.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    val failedCount by viewModel.failedCount.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.refreshStatus()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SSID Notifier") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings and log")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddRule,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add rule") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { WifiCard(wifi, latestConnection) }
            status?.let { status ->
                val needsLocalNetwork = rules.orEmpty().any { it.enabled && LocalNetwork.isLocal(it.request.url) }
                item { Warnings(status, needsLocalNetwork, onChanged = viewModel::refreshStatus) }
            }
            item {
                ActivityCard(latestDelivery, pendingCount, failedCount, onOpenSettings)
            }
            item { SectionTitle("Rules") }
            val currentRules = rules
            if (currentRules != null && currentRules.isEmpty()) {
                item {
                    Text(
                        "No rules yet. Add one to send a request when the phone connects to a Wi-Fi network.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(currentRules.orEmpty(), key = { it.id }) { rule ->
                RuleCard(rule, onClick = { onEditRule(rule.id) }, onEnabledChange = { viewModel.setEnabled(rule, it) })
            }
        }
    }
}

@Composable
private fun WifiCard(wifi: WifiReading?, latestConnection: Connection?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Wi-Fi", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            val (title, detail) = when {
                wifi == null -> "Checking…" to null
                !wifi.connected -> "Not connected" to null
                wifi.ssid == null -> "Name hidden" to "Android hides the network name: ${wifi.unknownReason}"
                else -> "\"${wifi.ssid}\"" to if (wifi.validated) "Connected" else "Connected, not validated yet"
            }
            Text(title, style = MaterialTheme.typography.headlineSmall)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            latestConnection?.let {
                Text(
                    "Last handled connection: \"${it.ssid}\" at ${Formats.time(it.detectedAt)} (${it.source})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ActivityCard(latest: Delivery?, pendingCount: Int, failedCount: Int, onOpenSettings: () -> Unit) {
    if (latest == null && pendingCount == 0 && failedCount == 0) return
    if (failedCount > 0) {
        WarningCard(
            title = "$failedCount request(s) failed in the last 7 days",
            text = "They were retried for a day and then given up on. See the log for details.",
        ) { TextButton(onClick = onOpenSettings) { Text("Open log") } }
        return
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Last request", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            latest?.let {
                val state = when (it.status) {
                    DeliveryStatus.SENT -> "sent"
                    DeliveryStatus.PENDING -> "waiting to retry" + (it.lastError?.let { e -> " ($e)" } ?: "")
                    DeliveryStatus.FAILED -> "failed"
                    DeliveryStatus.SUPERSEDED -> "replaced by a newer connection"
                }
                Text("\"${it.ruleName}\" at ${Formats.time(it.createdAt)}: $state", style = MaterialTheme.typography.bodyMedium)
            }
            if (pendingCount > 0) {
                Text("$pendingCount request(s) waiting to be retried", style = MaterialTheme.typography.bodyMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onOpenSettings) { Text("Open log") }
            }
        }
    }
}

@Composable
private fun RuleCard(rule: Rule, onClick: () -> Unit, onEnabledChange: (Boolean) -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(rule.displayName, style = MaterialTheme.typography.titleMedium)
                if (rule.name.isNotBlank()) {
                    Text("Wi-Fi \"${rule.ssid}\"", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "${rule.request.method} ${rule.request.url}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val extras = buildList {
                    if (rule.request.headers.isNotEmpty()) add("${rule.request.headers.size} header(s)")
                    if (rule.request.method.allowsBody && rule.request.bodyType != BodyType.NONE) {
                        add(if (rule.request.bodyType == BodyType.JSON) "JSON body" else "text body")
                    }
                }
                if (extras.isNotEmpty()) {
                    Text(
                        extras.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(checked = rule.enabled, onCheckedChange = onEnabledChange)
        }
    }
}

/** One card per thing that stops (or may stop) the app from working, each with a fix. */
@Composable
private fun Warnings(status: SystemStatus, needsLocalNetwork: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onChanged() }

    fun request(vararg names: String) = requestOrOpenSettings(context, activity, names, { permissions.launch(it) }) {
        settings.launch(it)
    }

    fun open(intent: Intent) = try {
        settings.launch(intent)
    } catch (e: ActivityNotFoundException) {
        settings.launch(appSettingsIntent(context))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!status.fineLocation) {
            WarningCard(
                "Location permission needed",
                "Android only tells apps the Wi-Fi name if they have location access. Nothing is sent without it.",
            ) {
                TextButton(onClick = {
                    request(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                }) { Text("Grant") }
            }
        } else if (!status.backgroundLocation) {
            WarningCard(
                "Allow location all the time",
                "Set location access to \"Allow all the time\", or the Wi-Fi name is hidden while the app is in the background.",
            ) {
                TextButton(onClick = { request(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }) { Text("Open") }
            }
        }
        if (!status.locationEnabled) {
            WarningCard("Location is off", "Android hides the Wi-Fi name while location is turned off.") {
                TextButton(onClick = { open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) { Text("Turn on") }
            }
        }
        if (!status.ignoringBatteryOptimizations) {
            WarningCard(
                "Battery optimization is on",
                "Without an exemption the app may get no network access while the phone is idle, and requests are delayed.",
            ) {
                TextButton(onClick = {
                    open(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            "package:${context.packageName}".toUri(),
                        ),
                    )
                }) { Text("Allow") }
            }
        }
        if (status.hibernationEnabled) {
            WarningCard(
                "App may be paused when unused",
                "Android pauses apps that haven't been opened for a few months, which silently stops every trigger. " +
                    "Turn off \"Pause app activity if unused\".",
            ) {
                TextButton(onClick = {
                    // Must be started for result.
                    open(IntentCompat.createManageUnusedAppRestrictionsIntent(context, context.packageName))
                }) { Text("Open") }
            }
        }
        if (!status.notifications) {
            WarningCard(
                "Notifications are off",
                "Used to tell you when a request could not be sent.",
                critical = false,
            ) {
                TextButton(onClick = { request(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow") }
            }
        }
        if (status.localNetwork == false) {
            WarningCard(
                "Local network access",
                if (needsLocalNetwork) {
                    "A rule sends to your local network. Without this permission those requests time out."
                } else {
                    "Needed if an endpoint is on your home network, such as 192.168.x.x or a .local name."
                },
                critical = needsLocalNetwork,
            ) {
                TextButton(onClick = { request(Manifest.permission.ACCESS_LOCAL_NETWORK) }) { Text("Allow") }
            }
        }
    }
}

/**
 * Asks for [permissions], or opens the app's settings page when Android won't show the dialog
 * any more (asked before, and denied without "ask again").
 */
private fun requestOrOpenSettings(
    context: Context,
    activity: Activity?,
    permissions: Array<out String>,
    launchRequest: (Array<String>) -> Unit,
    launchSettings: (Intent) -> Unit,
) {
    val prefs = context.getSharedPreferences("permission_requests", Context.MODE_PRIVATE)
    val key = permissions.first()
    val askedBefore = prefs.getBoolean(key, false)
    val canAsk = activity != null && permissions.any { activity.shouldShowRequestPermissionRationale(it) }
    if (askedBefore && !canAsk) {
        launchSettings(appSettingsIntent(context))
    } else {
        prefs.edit { putBoolean(key, true) }
        launchRequest(arrayOf(*permissions))
    }
}

private fun appSettingsIntent(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
