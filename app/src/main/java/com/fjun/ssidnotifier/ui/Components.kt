package com.fjun.ssidnotifier.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A problem that stops the app from working (or, when not [critical], might), with fixes. */
@Composable
fun WarningCard(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    critical: Boolean = true,
    actions: @Composable () -> Unit,
) {
    val colors = if (critical) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
    Card(modifier = modifier.fillMaxWidth(), colors = colors) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (critical) Icons.Default.Warning else Icons.Default.Info, contentDescription = null)
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(text, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                actions()
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 8.dp),
    )
}

object Formats {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val timeOfDay = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val dayAndTime = DateTimeFormatter.ofPattern("EEE d MMM HH:mm:ss")

    /** "14:03:05" today, "Mon 14 Dec 14:03:05" otherwise. */
    fun time(epochMs: Long): String {
        val dateTime = Instant.ofEpochMilli(epochMs).atZone(zone)
        return if (dateTime.toLocalDate() == LocalDate.now(zone)) {
            dateTime.format(timeOfDay)
        } else {
            dateTime.format(dayAndTime)
        }
    }
}
