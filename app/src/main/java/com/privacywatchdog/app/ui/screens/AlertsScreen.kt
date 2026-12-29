package com.privacywatchdog.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.privacywatchdog.app.data.ActionStatus
import com.privacywatchdog.app.data.RiskLevel
import com.privacywatchdog.app.data.SecurityIncidentEntity
import com.privacywatchdog.app.data.SensorType
import com.privacywatchdog.app.ui.components.ObsidianCard
import com.privacywatchdog.app.ui.components.StatusPill
import com.privacywatchdog.app.ui.components.actionColor
import com.privacywatchdog.app.ui.components.actionLabel
import com.privacywatchdog.app.ui.components.formatTime
import com.privacywatchdog.app.ui.components.riskColor
import com.privacywatchdog.app.ui.components.sensorIcon
import com.privacywatchdog.app.ui.theme.ObsidianColors

private enum class AlertFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    RESTRICTED("Restricted"),
    HIGH_RISK("High Risk")
}

@Composable
fun AlertsScreen(
    incidents: List<SecurityIncidentEntity>,
    isAccessibilityEnabled: Boolean,
    onAutoStop: (Long) -> Unit,
    onOpenAppSettings: (String) -> Unit,
    onDismiss: (Long) -> Unit,
    onWhitelist: (SecurityIncidentEntity) -> Unit
) {
    var activeFilter by remember { mutableStateOf(AlertFilter.ALL) }

    val filtered = remember(incidents, activeFilter) {
        when (activeFilter) {
            AlertFilter.ALL -> incidents
            AlertFilter.PENDING -> incidents.filter { it.actionTaken == ActionStatus.PENDING_APPROVAL }
            AlertFilter.RESTRICTED -> incidents.filter { it.isRestricted }
            AlertFilter.HIGH_RISK -> incidents.filter {
                it.riskLevel == RiskLevel.HIGH || it.riskLevel == RiskLevel.CRITICAL
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Alerts & Approvals",
                style = MaterialTheme.typography.headlineSmall,
                color = ObsidianColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlertFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ObsidianColors.ElectricBlue.copy(alpha = 0.22f),
                            selectedLabelColor = ObsidianColors.ElectricBlue
                        )
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ObsidianCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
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
                            text = "No incidents match this filter",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ObsidianColors.TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { incident ->
                ExpandableAlertCard(
                    incident = incident,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    onAutoStop = { onAutoStop(incident.id) },
                    onOpenAppSettings = { onOpenAppSettings(incident.packageName) },
                    onDismiss = { onDismiss(incident.id) },
                    onWhitelist = { onWhitelist(incident) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun ExpandableAlertCard(
    incident: SecurityIncidentEntity,
    isAccessibilityEnabled: Boolean,
    onAutoStop: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit,
    onWhitelist: () -> Unit
) {
    var expanded by remember { mutableStateOf(incident.actionTaken == ActionStatus.PENDING_APPROVAL) }

    ObsidianCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        borderColor = if (incident.actionTaken == ActionStatus.PENDING_APPROVAL) {
            ObsidianColors.Amber.copy(alpha = 0.45f)
        } else {
            ObsidianColors.Border
        }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = sensorIcon(incident.sensorType),
                    contentDescription = null,
                    tint = riskColor(incident.riskLevel),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = incident.appName,
                        style = MaterialTheme.typography.titleSmall,
                        color = ObsidianColors.TextPrimary
                    )
                    Text(
                        text = "${SensorType.displayName(incident.sensorType)} • ${formatTime(incident.timestampMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianColors.TextSecondary
                    )
                }
                StatusPill(actionLabel(incident.actionTaken), actionColor(incident.actionTaken))
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = ObsidianColors.TextSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = ObsidianColors.Border)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Package: ${incident.packageName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // AI Risk Assessment box
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = ObsidianColors.ElectricBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Risk: ${incident.riskLevel} · Rec: ${incident.aiRecommendation.replace('_', ' ')}",
                            style = MaterialTheme.typography.labelMedium,
                            color = riskColor(incident.riskLevel)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = incident.aiExplanation.ifBlank { "Background sensor access detected." },
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianColors.TextPrimary
                    )
                    Text(
                        text = "Source: ${incident.analyzedBy}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ObsidianColors.TextMuted,
                        modifier = Modifier.padding(top = 2.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isAccessibilityEnabled && incident.actionTaken == ActionStatus.PENDING_APPROVAL) {
                            Button(
                                onClick = onAutoStop,
                                colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Crimson),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Auto-Stop")
                            }
                        } else {
                            Button(
                                onClick = onOpenAppSettings,
                                colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.ElectricBlue),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("App Settings")
                            }
                        }

                        if (incident.actionTaken == ActionStatus.PENDING_APPROVAL) {
                            OutlinedButton(onClick = onDismiss) {
                                Text("Dismiss")
                            }
                        }

                        if (incident.actionTaken != ActionStatus.WHITELISTED) {
                            TextButton(onClick = onWhitelist) {
                                Text("Whitelist", color = ObsidianColors.Emerald)
                            }
                        }
                    }
                }
            }
        }
    }
}
