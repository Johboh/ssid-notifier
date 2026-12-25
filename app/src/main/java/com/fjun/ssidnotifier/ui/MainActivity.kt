package com.fjun.ssidnotifier.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fjun.ssidnotifier.ssidNotifierApp
import com.fjun.ssidnotifier.ui.edit.RuleEditScreen
import com.fjun.ssidnotifier.ui.home.HomeScreen
import com.fjun.ssidnotifier.ui.settings.LogScreen
import com.fjun.ssidnotifier.ui.settings.SettingsScreen
import com.fjun.ssidnotifier.ui.theme.SsidNotifierTheme
import com.fjun.ssidnotifier.ui.update.UpdateDialog
import kotlinx.serialization.Serializable

@Serializable
private object HomeRoute

/** [ruleId] 0 creates a new rule. */
@Serializable
private data class EditRuleRoute(val ruleId: Long = 0)

@Serializable
private object SettingsRoute

@Serializable
private object LogRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = ssidNotifierApp.container
        val updates = container.updates
        setContent {
            SsidNotifierTheme {
                val navController = rememberNavController()
                NavHost(navController, startDestination = HomeRoute) {
                    composable<HomeRoute> {
                        HomeScreen(
                            onAddRule = { navController.navigate(EditRuleRoute()) },
                            onEditRule = { navController.navigate(EditRuleRoute(it)) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                        )
                    }
                    composable<EditRuleRoute> { entry ->
                        RuleEditScreen(
                            ruleId = entry.toRoute<EditRuleRoute>().ruleId,
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable<SettingsRoute> {
                        SettingsScreen(
                            updates,
                            container.settings,
                            onOpenLog = { navController.navigate(LogRoute) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable<LogRoute> { LogScreen(onBack = { navController.popBackStack() }) }
                }
                UpdateDialog(updates)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Not only when the app starts: the monitor keeps the process alive for weeks.
        ssidNotifierApp.container.updates.opened()
    }
}
