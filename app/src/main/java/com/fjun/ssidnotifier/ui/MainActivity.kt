package com.fjun.ssidnotifier.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.fjun.ssidnotifier.ui.edit.RuleEditScreen
import com.fjun.ssidnotifier.ui.home.HomeScreen
import com.fjun.ssidnotifier.ui.log.LogScreen
import com.fjun.ssidnotifier.ui.theme.SsidNotifierTheme
import kotlinx.serialization.Serializable

@Serializable
private object HomeRoute

/** [ruleId] 0 creates a new rule. */
@Serializable
private data class EditRuleRoute(val ruleId: Long = 0)

@Serializable
private object LogRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SsidNotifierTheme {
                val navController = rememberNavController()
                NavHost(navController, startDestination = HomeRoute) {
                    composable<HomeRoute> {
                        HomeScreen(
                            onAddRule = { navController.navigate(EditRuleRoute()) },
                            onEditRule = { navController.navigate(EditRuleRoute(it)) },
                            onOpenLog = { navController.navigate(LogRoute) },
                        )
                    }
                    composable<EditRuleRoute> { entry ->
                        RuleEditScreen(
                            ruleId = entry.toRoute<EditRuleRoute>().ruleId,
                            onDone = { navController.popBackStack() },
                        )
                    }
                    composable<LogRoute> {
                        LogScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}
