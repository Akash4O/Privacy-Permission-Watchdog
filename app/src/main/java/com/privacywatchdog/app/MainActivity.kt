package com.privacywatchdog.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacywatchdog.app.ui.WatchdogViewModel
import com.privacywatchdog.app.ui.screens.AiAdvisorScreen
import com.privacywatchdog.app.ui.screens.AlertsScreen
import com.privacywatchdog.app.ui.screens.DashboardScreen
import com.privacywatchdog.app.ui.screens.OnboardingScreen
import com.privacywatchdog.app.ui.screens.SettingsScreen
import com.privacywatchdog.app.ui.theme.ObsidianColors
import com.privacywatchdog.app.ui.theme.PrivacyWatchdogTheme

class MainActivity : ComponentActivity() {

    private val viewModel: WatchdogViewModel by viewModels()

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            viewModel.refreshEnvironment()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            PrivacyWatchdogTheme {
                WatchdogRoot(
                    viewModel = viewModel,
                    onRequestNotificationPermission = ::requestNotificationPermission
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshEnvironment()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.openNotificationSettings()
    }
}

private data class ConsoleTab(val label: String, val icon: ImageVector)

@Composable
private fun WatchdogRoot(
    viewModel: WatchdogViewModel,
    onRequestNotificationPermission: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasUsageAccess by viewModel.hasUsageAccess.collectAsStateWithLifecycle()
    val hasNotificationAccess by viewModel.hasNotificationAccess.collectAsStateWithLifecycle()
    val isIgnoringBatteryOpt by viewModel.isIgnoringBatteryOpt.collectAsStateWithLifecycle()

    if (!settings.hasCompletedOnboarding) {
        OnboardingScreen(
            hasUsageAccess = hasUsageAccess,
            hasNotificationAccess = hasNotificationAccess,
            isIgnoringBatteryOpt = isIgnoringBatteryOpt,
            onAllowUsageAccess = viewModel::openUsageAccessSettings,
            onAllowNotifications = onRequestNotificationPermission,
            onDisableBatteryOpt = viewModel::openBatteryOptimizationSettings,
            onFinishOnboarding = viewModel::completeOnboardingAndStart
        )
        return
    }

    val tabs = listOf(
        ConsoleTab("Dashboard", Icons.Rounded.Shield),
        ConsoleTab("Alerts", Icons.Rounded.NotificationsActive),
        ConsoleTab("Advisor", Icons.Rounded.AutoAwesome),
        ConsoleTab("Settings", Icons.Rounded.Settings)
    )

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    val incidents by viewModel.incidents.collectAsStateWithLifecycle()
    val alertsToday by viewModel.alertsToday.collectAsStateWithLifecycle()
    val flaggedApps by viewModel.flaggedApps.collectAsStateWithLifecycle()
    val unreviewedCount by viewModel.unreviewedCount.collectAsStateWithLifecycle()
    val whitelist by viewModel.whitelist.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isChatLoading by viewModel.isChatLoading.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val isTesting by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(
                modifier = Modifier.navigationBarsPadding(),
                containerColor = ObsidianColors.Card,
                tonalElevation = 0.dp
            ) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = {
                            if (index == 1 && unreviewedCount > 0) {
                                BadgedBox(badge = {
                                    Badge(containerColor = ObsidianColors.Amber) {
                                        Text(unreviewedCount.toString())
                                    }
                                }) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ObsidianColors.ElectricBlue,
                            selectedTextColor = ObsidianColors.ElectricBlue,
                            unselectedIconColor = ObsidianColors.TextSecondary,
                            unselectedTextColor = ObsidianColors.TextSecondary,
                            indicatorColor = ObsidianColors.ElectricBlue.copy(alpha = 0.14f)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    settings = settings,
                    hasUsageAccess = hasUsageAccess,
                    hasNotificationAccess = hasNotificationAccess,
                    isIgnoringBatteryOpt = isIgnoringBatteryOpt,
                    alertsToday = alertsToday,
                    flaggedApps = flaggedApps,
                    needsReviewCount = unreviewedCount,
                    recentIncidents = incidents,
                    onRefreshEnvironment = viewModel::refreshEnvironment,
                    onOpenUsageAccess = viewModel::openUsageAccessSettings,
                    onOpenNotifications = onRequestNotificationPermission,
                    onOpenBatteryOpt = viewModel::openBatteryOptimizationSettings,
                    onToggleWatchdog = viewModel::toggleWatchdog,
                    onRunScan = viewModel::runManualScan
                )
                1 -> AlertsScreen(
                    incidents = incidents,
                    onManageApp = viewModel::openAppSettings,
                    onDismiss = viewModel::dismissIncident,
                    onTrustApp = viewModel::whitelistFromIncident
                )
                2 -> AiAdvisorScreen(
                    hasGeminiKey = settings.hasGeminiApiKey,
                    geminiModel = settings.geminiModel,
                    messages = chatMessages,
                    isLoading = isChatLoading,
                    onSendQuestion = viewModel::sendAdvisorQuestion
                )
                3 -> SettingsScreen(
                    settings = settings,
                    whitelist = whitelist,
                    installedApps = installedApps,
                    connectionStatus = connectionStatus,
                    isTestingConnection = isTesting,
                    hasUsageAccess = hasUsageAccess,
                    hasNotificationAccess = hasNotificationAccess,
                    isIgnoringBatteryOpt = isIgnoringBatteryOpt,
                    onSaveApiKey = viewModel::saveGeminiKey,
                    onSelectModel = viewModel::updateGeminiModel,
                    onTestConnection = viewModel::testGeminiConnection,
                    onSelectTier = viewModel::updateDefaultTier,
                    onToggleAdaptivePolling = viewModel::updateAdaptivePolling,
                    onUpdateWakeUpThreshold = viewModel::updateWakeUpThreshold,
                    onOpenUsageAccess = viewModel::openUsageAccessSettings,
                    onOpenNotifications = onRequestNotificationPermission,
                    onOpenBatteryOpt = viewModel::openBatteryOptimizationSettings,
                    onClearAllLogs = viewModel::clearAllLogs,
                    onToggleWhitelist = viewModel::toggleWhitelistApp
                )
            }
        }
    }
}
