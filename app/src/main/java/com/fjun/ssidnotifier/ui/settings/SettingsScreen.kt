package com.fjun.ssidnotifier.ui.settings

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fjun.ssidnotifier.data.Attempt
import com.fjun.ssidnotifier.data.DeliveryStatus
import com.fjun.ssidnotifier.data.DeliveryWithAttempts
import com.fjun.ssidnotifier.data.LogEvent
import com.fjun.ssidnotifier.data.LogLevel
import com.fjun.ssidnotifier.msShort
import com.fjun.ssidnotifier.system.AppSettings
import com.fjun.ssidnotifier.ui.Formats
import com.fjun.ssidnotifier.ui.SectionTitle
import com.fjun.ssidnotifier.ui.update.VersionSetting
import com.fjun.ssidnotifier.update.GitHubReleases
import com.fjun.ssidnotifier.update.Updates

/** The few settings there are, and below them the log. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(updates: Updates, settings: AppSettings, onBack: () -> Unit) {
    val context = LocalContext.current
    val viewModel = viewModel { LogViewModel(context.applicationContext as Application) }
    val deliveries by viewModel.deliveries.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val problemsOnly by viewModel.problemsOnly.collectAsStateWithLifecycle()
    val updateCheck by settings.updateCheck.collectAsStateWithLifecycle()
    val betas by settings.betas.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings and log") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            VersionSetting(updates, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            if (updates.supported) {
                VersionsSetting(betas) {
                    settings.setBetas(it)
                    updates.channelChanged()
                }
            }
            SwitchSetting("Check for updates when the app opens", updateCheck, settings::setUpdateCheck)
            ProjectLink()
            SectionTitle("Log", Modifier.padding(horizontal = 16.dp))
            PrimaryTabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Requests") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Events") })
            }
            when (tab) {
                0 -> DeliveryList(deliveries)
                else -> EventList(events, problemsOnly, viewModel::setProblemsOnly)
            }
        }
    }
}

@Composable
private fun SwitchSetting(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Stable or Beta. */
@Composable
private fun VersionsSetting(betas: Boolean, onChange: (Boolean) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clickable { menu = true }.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Which versions to install", style = MaterialTheme.typography.bodyLarge)
                Text(
                    versionsText(betas),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            for (choice in listOf(false, true)) {
                DropdownMenuItem(text = { Text(versionsText(choice)) }, onClick = {
                    menu = false
                    if (choice != betas) onChange(choice)
                })
            }
        }
    }
}

private fun versionsText(betas: Boolean) = if (betas) "Beta: also new changes that are not released yet" else "Stable: only released versions"

/** Opens the page of the app on GitHub. */
@Composable
private fun ProjectLink() {
    val uriHandler = LocalUriHandler.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                try {
                    uriHandler.openUri(GitHubReleases.PROJECT)
                } catch (_: IllegalArgumentException) {
                    // No browser: the address is there to read.
                }
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("SSID Notifier on GitHub", style = MaterialTheme.typography.bodyLarge)
            Text(
                GitHubReleases.PROJECT.removePrefix("https://"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

@Composable
private fun DeliveryList(deliveries: List<DeliveryWithAttempts>?) {
    if (deliveries == null) return
    if (deliveries.isEmpty()) {
        EmptyText("No requests yet. They appear here when the phone connects to a network that has a rule.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(deliveries, key = { it.delivery.id }) { DeliveryCard(it) }
    }
}

@Composable
private fun DeliveryCard(item: DeliveryWithAttempts) {
    val delivery = item.delivery
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(delivery.ruleName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusLabel(delivery.status)
            }
            Text(
                "Connected to \"${delivery.ssid}\" at ${Formats.time(delivery.createdAt)}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "${delivery.request.method} ${delivery.request.url}",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            if (delivery.status == DeliveryStatus.PENDING) {
                Text(
                    "Next attempt at ${Formats.time(delivery.nextAttemptAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            val attempts = item.attempts.sortedBy { it.startedAt }
            if (attempts.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 4.dp))
            val shown = attempts.takeLast(MAX_ATTEMPTS_SHOWN)
            if (attempts.size > shown.size) {
                Text(
                    "${attempts.size - shown.size} earlier attempt(s) not shown",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            shown.forEach { AttemptRow(it) }
        }
    }
}

private const val MAX_ATTEMPTS_SHOWN = 5

@Composable
private fun AttemptRow(attempt: Attempt) {
    val color = if (attempt.success) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
    val outcome = when {
        attempt.httpCode != null -> "HTTP ${attempt.httpCode}"
        else -> attempt.error ?: "failed"
    }
    Column {
        Text(
            "${Formats.time(attempt.startedAt)}  $outcome",
            style = MaterialTheme.typography.bodySmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "${attempt.trigger} · via ${attempt.route} · ${attempt.durationMs.msShort()}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (attempt.httpCode != null && !attempt.success) {
            attempt.responseSnippet?.let {
                Text(it.take(200), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun StatusLabel(status: DeliveryStatus) {
    val (text, container, content) = when (status) {
        DeliveryStatus.SENT -> Triple("Sent", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        DeliveryStatus.PENDING -> Triple("Retrying", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        DeliveryStatus.FAILED -> Triple("Failed", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        DeliveryStatus.SUPERSEDED -> Triple("Replaced", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Box(
        Modifier
            .background(container, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, color = content, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun EventList(events: List<LogEvent>?, problemsOnly: Boolean, onProblemsOnly: (Boolean) -> Unit) {
    Column {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            FilterChip(
                selected = problemsOnly,
                onClick = { onProblemsOnly(!problemsOnly) },
                label = { Text("Problems only") },
            )
        }
        if (events == null) return
        if (events.isEmpty()) {
            EmptyText(if (problemsOnly) "No problems in the last 7 days." else "Nothing logged yet.")
            return
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(events, key = { it.id }) { event ->
                EventRow(event)
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun EventRow(event: LogEvent) {
    val levelColor = when (event.level) {
        LogLevel.INFO -> Color.Transparent
        LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
        LogLevel.ERROR -> MaterialTheme.colorScheme.error
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.padding(top = 6.dp).size(8.dp).background(levelColor, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(
                "${Formats.time(event.time)} · ${event.category.name.lowercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                event.message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (event.level == LogLevel.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}
