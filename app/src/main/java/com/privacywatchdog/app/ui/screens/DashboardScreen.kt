package com.privacywatchdog.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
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
import com.privacywatchdog.app.shizuku.ShizukuStatus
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
    shizukuStatus: ShizukuStatus,
    settings: WatchdogSettings,
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    isIgnoringBatteryOpt: Boolean,
    blockedToday: Int,
    restrictedApps: Int,
    pendingApprovals: Int,
    recentIncidents: List<SecurityIncidentEntity>,
    onRequestShizuku: () -> Unit,
    onRefreshEnvironment: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenBatteryOpt: () -> Unit,
    onToggleWatchdog: (Boolean) -> Unit,
    onRunScan: () -> Unit
) {
    val activeAccent by animateColorAsState(
        targetValue = if (settings.isMonitoringEnabled && shizukuStatus.isReady) {
            ObsidianColors.Emerald
        } else if (settings.isMonitoringEnabled) {
            ObsidianColors.Amber
        } else {
            ObsidianColors.TextMuted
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
                        text = "Standalone On-Device Sensor Guard",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianColors.TextSecondary
                    )
                }
                StatusPill(
                    text = if (shizukuStatus.isReady) "SHIZUKU ON" else "SHIZUKU OFF",
                    accent = if (shizukuStatus.isReady) ObsidianColors.Emerald else ObsidianColors.Crimson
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
                                    settings.isMonitoringEnabled && shizukuStatus.isReady -> "Device Protected"
                                    settings.isMonitoringEnabled -> "Action Needed"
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
                            Text("Scan Now")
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

        // In-app Shizuku Setup Guide when not running/authorized
        item {
            AnimatedVisibility(visible = !shizukuStatus.isReady) {
                ObsidianCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = ObsidianColors.Amber.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = ObsidianColors.Amber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Shizuku Setup Guide",
                                style = MaterialTheme.typography.titleSmall,
                                color = ObsidianColors.Amber
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (!shizukuStatus.isBinderAlive) {
                                "1. Open Shizuku and enable Wireless Debugging.\n" +
                                    "2. Pair with your 6-digit Developer Options code.\n" +
                                    "3. Tap Start in Shizuku, then tap Refresh here."
                            } else {
                                "Shizuku is running! Tap Authorize below so Watchdog can monitor sensors and enforce restrictions without root."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ObsidianColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (shizukuStatus.isBinderAlive && !shizukuStatus.isPermissionGranted) {
                            Button(
                                onClick = onRequestShizuku,
                                colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Amber)
                            ) {
                                Text("Authorize Shizuku", color = Color.Black)
                            }
                        } else {
                            OutlinedButton(onClick = onRefreshEnvironment) {
                                Text("Check Shizuku Status")
                            }
                        }
                    }
                }
            }
        }

        // Permissions & Battery setup shortcuts when anything is missing
        item {
            val missingAny = !hasUsageAccess || !hasNotificationAccess || !isIgnoringBatteryOpt
            AnimatedVisibility(visible = missingAny) {
                ObsidianCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = ObsidianColors.ElectricBlue.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Recommended Setup Shortcuts",
                            style = MaterialTheme.typography.titleSmall,
                            color = ObsidianColors.ElectricBlue
                        )
                        if (!hasUsageAccess) {
                            PermissionShortcutRow(
                                title = "Usage Access",
                                subtitle = "Detect foreground apps & background wake-ups.",
                                actionLabel = "Grant",
                                onClick = onOpenUsageAccess
                            )
                        }
                        if (!hasNotificationAccess) {
                            PermissionShortcutRow(
                                title = "Notifications",
                                subtitle = "Receive alerts & Undo/Approve action buttons.",
                                actionLabel = "Enable",
                                onClick = onOpenNotifications
                            )
                        }
                        if (!isIgnoringBatteryOpt) {
                            PermissionShortcutRow(
                                title = "Battery Optimization",
                                subtitle = "Exempt Watchdog so OEMs don't stop monitoring.",
                                actionLabel = "Exempt",
                                onClick = onOpenBatteryOpt
                            )
                        }
                    }
                }
            }
        }

        // 3-column Metric Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricBox("Blocked Today", blockedToday.toString(), ObsidianColors.Crimson, Modifier.weight(1f))
                MetricBox("Restricted Apps", restrictedApps.toString(), ObsidianColors.ElectricBlue, Modifier.weight(1f))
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
private fun PermissionShortcutRow(
    title: String,
    subtitle: String,
    actionLabel: String,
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
        OutlinedButton(onClick = onClick) {
            Text(actionLabel)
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
