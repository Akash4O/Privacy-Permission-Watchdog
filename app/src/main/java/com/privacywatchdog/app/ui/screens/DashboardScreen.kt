package com.privacywatchdog.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.privacywatchdog.app.data.EnforcementTier
import com.privacywatchdog.app.data.SecurityIncidentEntity
import com.privacywatchdog.app.data.SensorType
import com.privacywatchdog.app.data.WatchdogSettings
import com.privacywatchdog.app.ui.components.ObsidianCard
import com.privacywatchdog.app.ui.components.StatusPill
import com.privacywatchdog.app.ui.components.actionColor
import com.privacywatchdog.app.ui.components.actionLabel
import com.privacywatchdog.app.ui.components.formatTime
import com.privacywatchdog.app.ui.components.riskColor
import com.privacywatchdog.app.ui.components.sensorIcon
import com.privacywatchdog.app.ui.theme.ObsidianColors

@Composable
fun DashboardScreen(
    settings: WatchdogSettings,
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    isIgnoringBatteryOpt: Boolean,
    isAccessibilityEnabled: Boolean,
    blockedToday: Int,
    restrictedApps: Int,
    pendingApprovals: Int,
    recentIncidents: List<SecurityIncidentEntity>,
    onRefreshEnvironment: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenBatteryOpt: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onToggleWatchdog: (Boolean) -> Unit,
    onRunScan: () -> Unit
) {
    val activeAccent by animateColorAsState(
        targetValue = when {
            settings.isMonitoringEnabled && hasUsageAccess -> ObsidianColors.Emerald
            settings.isMonitoringEnabled -> ObsidianColors.Amber
            else -> ObsidianColors.TextMuted
        },
        animationSpec = tween(400),
        label = "shield_accent"
    )

    val pulseTransition = rememberInfiniteTransition(label = "shield_pulse")
    val shieldScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (settings.isMonitoringEnabled) 1.07f else 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "scale"
    )

    val coreReady = hasUsageAccess && hasNotificationAccess && isIgnoringBatteryOpt

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Privacy Watchdog",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ObsidianColors.TextPrimary
                    )
                    Text(
                        text = "100% Standalone · Zero Root or PC Setup",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianColors.TextSecondary
                    )
                }
                StatusPill(
                    text = if (coreReady) "HEALTHY" else "SETUP",
                    accent = if (coreReady) ObsidianColors.Emerald else ObsidianColors.Amber
                )
            }
        }

        // Hero Protection Status Card
        item {
            ObsidianCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = activeAccent.copy(alpha = 0.4f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .scale(shieldScale)
                                .clip(CircleShape)
                                .background(activeAccent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = activeAccent,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    settings.isMonitoringEnabled && hasUsageAccess -> "Device Protected"
                                    settings.isMonitoringEnabled -> "Grant Usage Access"
                                    else -> "Monitoring Paused"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = activeAccent
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val tierLabel = EnforcementTier.fromInt(settings.defaultEnforcementTier).label
                            Text(
                                text = "$tierLabel • ${if (settings.adaptivePollingEnabled) "Adaptive 60s/4m" else "60s poll"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ObsidianColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = settings.isMonitoringEnabled,
                            onCheckedChange = onToggleWatchdog,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ObsidianColors.Emerald,
                                uncheckedBorderColor = ObsidianColors.Border
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onRunScan,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.ElectricBlue)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan & Audit")
                        }
                        OutlinedButton(
                            onClick = onRefreshEnvironment,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Refresh")
                        }
                    }
                }
            }
        }

        // Permissions Health Card
        item {
            ObsidianCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (coreReady) ObsidianColors.Border else ObsidianColors.Amber.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.HealthAndSafety,
                            contentDescription = null,
                            tint = if (coreReady) ObsidianColors.Emerald else ObsidianColors.Amber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Permissions Health",
                            style = MaterialTheme.typography.titleSmall,
                            color = ObsidianColors.TextPrimary
                        )
                    }
                    HealthStatusRow(
                        title = "Usage Access",
                        subtitle = "Detect background & screen-off activity",
                        enabled = hasUsageAccess,
                        actionLabel = "Grant",
                        optional = false,
                        onClick = onOpenUsageAccess
                    )
                    HealthStatusRow(
                        title = "Notifications",
                        subtitle = "Alerts with 1-tap Open App Settings",
                        enabled = hasNotificationAccess,
                        actionLabel = "Enable",
                        optional = false,
                        onClick = onOpenNotifications
                    )
                    HealthStatusRow(
                        title = "Battery Unrestricted",
                        subtitle = "Prevent OEMs from stopping Watchdog",
                        enabled = isIgnoringBatteryOpt,
                        actionLabel = "Exempt",
                        optional = false,
                        onClick = onOpenBatteryOpt
                    )
                    HealthStatusRow(
                        title = "Accessibility Auto-Stop",
                        subtitle = "Optional helper for Tier 2 (Settings-only)",
                        enabled = isAccessibilityEnabled,
                        actionLabel = "Enable",
                        optional = true,
                        onClick = onOpenAccessibility
                    )
                }
            }
        }

        // 3-column Metric Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox("Auto-Stopped", blockedToday.toString(), ObsidianColors.Crimson, Modifier.weight(1f))
                MetricBox("Flagged Apps", restrictedApps.toString(), ObsidianColors.ElectricBlue, Modifier.weight(1f))
                MetricBox("Pending", pendingApprovals.toString(), ObsidianColors.Amber, Modifier.weight(1f))
            }
        }

        // Live Activity Feed
        item {
            Text(
                text = "Live Activity Feed",
                style = MaterialTheme.typography.titleMedium,
                color = ObsidianColors.TextPrimary
            )
        }

        if (recentIncidents.isEmpty()) {
            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = ObsidianColors.Emerald,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "All quiet — no unauthorized background activity detected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ObsidianColors.TextSecondary
                        )
                    }
                }
            }
        } else {
            items(recentIncidents.take(15), key = { it.id }) { incident ->
                TimelineIncidentRow(incident)
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun HealthStatusRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    actionLabel: String,
    optional: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = ObsidianColors.TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ObsidianColors.TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (enabled) {
            StatusPill("OK", ObsidianColors.Emerald)
        } else if (optional) {
            OutlinedButton(onClick = onClick) {
                Text("Optional")
            }
        } else {
            OutlinedButton(onClick = onClick) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    ObsidianCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ObsidianColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimelineIncidentRow(incident: SecurityIncidentEntity) {
    ObsidianCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(riskColor(incident.riskLevel).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = sensorIcon(incident.sensorType),
                    contentDescription = null,
                    tint = riskColor(incident.riskLevel),
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = incident.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = ObsidianColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${SensorType.displayName(incident.sensorType)} • ${formatTime(incident.timestampMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(incident.riskLevel, riskColor(incident.riskLevel))
                Text(
                    text = actionLabel(incident.actionTaken),
                    style = MaterialTheme.typography.labelSmall,
                    color = actionColor(incident.actionTaken)
                )
            }
        }
    }
}
