package com.privacywatchdog.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.privacywatchdog.app.data.ActionStatus
import com.privacywatchdog.app.data.RiskLevel
import com.privacywatchdog.app.data.SensorType
import com.privacywatchdog.app.ui.theme.ObsidianColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ObsidianCard(
    modifier: Modifier = Modifier,
    containerColor: Color = ObsidianColors.Card,
    borderColor: Color = ObsidianColors.Border,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        content = content
    )
}

@Composable
fun StatusPill(text: String, accent: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent
        )
    }
}

fun riskColor(riskLevel: String): Color = when (riskLevel) {
    RiskLevel.CRITICAL, RiskLevel.HIGH -> ObsidianColors.Crimson
    RiskLevel.MEDIUM -> ObsidianColors.Amber
    RiskLevel.LOW -> ObsidianColors.Emerald
    else -> ObsidianColors.TextSecondary
}

fun actionColor(action: String): Color = when (action) {
    ActionStatus.RESTRICTED, ActionStatus.APPROVED_RESTRICTED -> ObsidianColors.Crimson
    ActionStatus.PENDING_APPROVAL -> ObsidianColors.Amber
    ActionStatus.WHITELISTED, ActionStatus.UNDONE -> ObsidianColors.Emerald
    else -> ObsidianColors.ElectricBlue
}

fun actionLabel(action: String): String = when (action) {
    ActionStatus.LOGGED_ONLY -> "Logged"
    ActionStatus.RESTRICTED -> "Restricted"
    ActionStatus.PENDING_APPROVAL -> "Pending"
    ActionStatus.APPROVED_RESTRICTED -> "Blocked"
    ActionStatus.UNDONE -> "Restored"
    ActionStatus.WHITELISTED -> "Whitelisted"
    ActionStatus.DISMISSED -> "Dismissed"
    else -> action
}

fun sensorIcon(sensorType: String): ImageVector = when (sensorType) {
    SensorType.CAMERA -> Icons.Rounded.CameraAlt
    SensorType.RECORD_AUDIO -> Icons.Rounded.Mic
    SensorType.FINE_LOCATION, SensorType.COARSE_LOCATION -> Icons.Rounded.LocationOn
    SensorType.BG_WAKEUP -> Icons.Rounded.PowerSettingsNew
    else -> Icons.Rounded.Warning
}

fun formatTime(timestampMs: Long): String {
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMs))
}
