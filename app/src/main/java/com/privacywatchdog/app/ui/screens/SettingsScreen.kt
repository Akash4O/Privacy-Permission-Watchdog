package com.privacywatchdog.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.privacywatchdog.app.data.EnforcementTier
import com.privacywatchdog.app.data.InstalledAppInfo
import com.privacywatchdog.app.data.WatchdogSettings
import com.privacywatchdog.app.data.WhitelistEntity
import com.privacywatchdog.app.ui.components.ObsidianCard
import com.privacywatchdog.app.ui.components.StatusPill
import com.privacywatchdog.app.ui.theme.ObsidianColors

@Composable
fun SettingsScreen(
    settings: WatchdogSettings,
    whitelist: List<WhitelistEntity>,
    installedApps: List<InstalledAppInfo>,
    connectionStatus: String?,
    isTestingConnection: Boolean,
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    isIgnoringBatteryOpt: Boolean,
    onSaveApiKey: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onTestConnection: (String, String) -> Unit,
    onSelectTier: (Int) -> Unit,
    onToggleAdaptivePolling: (Boolean) -> Unit,
    onUpdateWakeUpThreshold: (Int) -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenBatteryOpt: () -> Unit,
    onClearAllLogs: () -> Unit,
    onToggleWhitelist: (InstalledAppInfo, Boolean) -> Unit
) {
    var keyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearLogsDialog by remember { mutableStateOf(false) }

    val whitelistedSet = remember(whitelist) { whitelist.map { it.packageName }.toSet() }
    val filteredApps = remember(installedApps, searchQuery, whitelistedSet) {
        val q = searchQuery.trim().lowercase()
        val list = if (q.isEmpty()) installedApps else installedApps.filter {
            it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
        list.sortedByDescending { it.packageName in whitelistedSet }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = ObsidianColors.TextPrimary
            )
        }

        // Alert Style selector (2 Play-Store-safe tiers)
        item {
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Alert Style", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    EnforcementTier.entries.forEach { tier ->
                        val selected = settings.defaultEnforcementTier == tier.value
                        val borderCol by animateColorAsState(
                            if (selected) ObsidianColors.ElectricBlue else ObsidianColors.Border,
                            label = "tier_border"
                        )
                        ObsidianCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { onSelectTier(tier.value) },
                            containerColor = if (selected) ObsidianColors.ElectricBlue.copy(alpha = 0.08f) else ObsidianColors.CardElevated,
                            borderColor = borderCol
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelectTier(tier.value) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tier.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        tier.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ObsidianColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Permissions & Battery Setup Card
        item {
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = ObsidianColors.ElectricBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Permissions & Battery", style = MaterialTheme.typography.titleMedium)
                    }
                    SettingsShortcutRow(
                        label = "Usage Access",
                        granted = hasUsageAccess,
                        onClick = onOpenUsageAccess
                    )
                    SettingsShortcutRow(
                        label = "Notifications",
                        granted = hasNotificationAccess,
                        onClick = onOpenNotifications
                    )
                    SettingsShortcutRow(
                        label = "Battery Unrestricted",
                        granted = isIgnoringBatteryOpt,
                        onClick = onOpenBatteryOpt
                    )
                }
            }
        }

        // Battery & Adaptive Polling Card
        item {
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            tint = ObsidianColors.Emerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Battery Saving", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Adaptive Checking", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Checks more often while screen is on, slower while off.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ObsidianColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = settings.adaptivePollingEnabled,
                            onCheckedChange = onToggleAdaptivePolling,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ObsidianColors.Emerald
                            )
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Background Activity Threshold: ${settings.wakeUpThresholdMinutes} min",
                        style = MaterialTheme.typography.labelMedium,
                        color = ObsidianColors.ElectricBlue
                    )
                    Slider(
                        value = settings.wakeUpThresholdMinutes.toFloat(),
                        onValueChange = { onUpdateWakeUpThreshold(it.toInt()) },
                        valueRange = 2f..60f
                    )
                }
            }
        }

        // Activity History / Clear All Logs Card
        item {
            ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            tint = ObsidianColors.Crimson,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Activity History", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Records older than 30 days are cleaned up automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { showClearLogsDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear All Logs", color = ObsidianColors.Crimson)
                    }
                }
            }
        }

        // Expandable (collapsed by default) Advanced: AI Security Advisor (Optional)
        item {
            ObsidianCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { advancedExpanded = !advancedExpanded }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ObsidianColors.ElectricBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Advanced: AI Security Advisor (Optional)",
                                style = MaterialTheme.typography.titleSmall,
                                color = ObsidianColors.TextPrimary
                            )
                            Text(
                                text = if (settings.hasGeminiApiKey) "Gemini connected"
                                else "Using built-in offline checks (recommended)",
                                style = MaterialTheme.typography.bodySmall,
                                color = ObsidianColors.TextSecondary
                            )
                        }
                        Icon(
                            imageVector = if (advancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = ObsidianColors.TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = advancedExpanded) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Optional Gemini API key (encrypted on-device)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ObsidianColors.TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(
                                    text = if (settings.hasGeminiApiKey) "SAVED" else "OFF",
                                    accent = if (settings.hasGeminiApiKey) ObsidianColors.Emerald else ObsidianColors.TextMuted
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = keyInput,
                                onValueChange = { keyInput = it },
                                label = { Text(if (settings.hasGeminiApiKey) "Replace Gemini API Key" else "Gemini API Key") },
                                placeholder = { Text("Paste key from Google AI Studio") },
                                singleLine = true,
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showKey = !showKey }) {
                                        Icon(
                                            if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Toggle visibility"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Box {
                                OutlinedButton(
                                    onClick = { modelMenuExpanded = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Model: ${settings.geminiModel}")
                                }
                                DropdownMenu(
                                    expanded = modelMenuExpanded,
                                    onDismissRequest = { modelMenuExpanded = false }
                                ) {
                                    WatchdogSettings.AVAILABLE_MODELS.forEach { model ->
                                        DropdownMenuItem(
                                            text = { Text(model) },
                                            onClick = {
                                                onSelectModel(model)
                                                modelMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        onSaveApiKey(keyInput)
                                        keyInput = ""
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.ElectricBlue)
                                ) {
                                    Text("Save Key")
                                }
                                OutlinedButton(
                                    onClick = { onTestConnection(keyInput, settings.geminiModel) },
                                    enabled = !isTestingConnection,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isTestingConnection) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text("Test Connection")
                                    }
                                }
                            }
                            connectionStatus?.let { msg ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ObsidianColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Trusted Apps (Whitelist) header + search
        item {
            Text(
                text = "Trusted Apps (${whitelist.size})",
                style = MaterialTheme.typography.titleMedium,
                color = ObsidianColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search installed apps...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filteredApps.take(60), key = { it.packageName }) { appInfo ->
            val isTrusted = appInfo.packageName in whitelistedSet
            ObsidianCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (isTrusted) ObsidianColors.Emerald.copy(alpha = 0.4f) else ObsidianColors.Border
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(appInfo.appName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            appInfo.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = ObsidianColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = isTrusted,
                        onCheckedChange = { onToggleWhitelist(appInfo, isTrusted) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ObsidianColors.Emerald
                        )
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showClearLogsDialog) {
        AlertDialog(
            onDismissRequest = { showClearLogsDialog = false },
            containerColor = ObsidianColors.Card,
            title = { Text("Clear all history?") },
            text = {
                Text(
                    "This removes all past activity alerts from this phone. Your trusted apps and settings will stay safe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianColors.TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllLogs()
                        showClearLogsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Crimson)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLogsDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsShortcutRow(label: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                text = if (granted) "Allowed" else "Tap to set up",
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) ObsidianColors.Emerald else ObsidianColors.Amber
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        OutlinedButton(onClick = onClick) {
            Text("Open")
        }
    }
}
