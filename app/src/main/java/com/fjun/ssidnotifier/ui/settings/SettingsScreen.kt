package com.fjun.ssidnotifier.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fjun.ssidnotifier.system.AppSettings
import com.fjun.ssidnotifier.ui.update.UpdatesGroup
import com.fjun.ssidnotifier.update.GitHubReleases
import com.fjun.ssidnotifier.update.Updates

/** The settings of the app itself; what to send, and when, is in the rules. */
@Composable
fun SettingsScreen(updates: Updates, settings: AppSettings, onOpenLog: () -> Unit, onBack: () -> Unit) {
    val updateCheck by settings.updateCheck.collectAsStateWithLifecycle()
    val betas by settings.betas.collectAsStateWithLifecycle()
    SettingsScaffold("Settings", onBack) {
        SettingsGroup("What has happened") {
            SettingsLink("Log", "The requests that were sent, and what the app has done", onOpenLog, Icons.AutoMirrored.Outlined.List)
        }
        UpdatesGroup(
            updates,
            betas,
            onBetas = {
                settings.setBetas(it)
                updates.channelChanged()
            },
            updateCheck,
            settings::setUpdateCheck,
        )
        SettingsGroup("On GitHub") { SettingsWebLink("See the project on GitHub", GitHubReleases.PROJECT) }
    }
}
