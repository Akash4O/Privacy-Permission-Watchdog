package com.privacywatchdog.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.privacywatchdog.app.ui.components.ObsidianCard
import com.privacywatchdog.app.ui.theme.ObsidianColors

/**
 * Clean, non-technical 3-step onboarding for everyday users:
 *   1. Welcome
 *   2. Quick Setup (Usage Access + Notifications + optional Battery Optimization)
 *   3. Start Protecting
 */
@Composable
fun OnboardingScreen(
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    isIgnoringBatteryOpt: Boolean,
    onAllowUsageAccess: () -> Unit,
    onAllowNotifications: () -> Unit,
    onDisableBatteryOpt: () -> Unit,
    onFinishOnboarding: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Step progress dots
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) { index ->
                val active = index == step
                val color by animateColorAsState(
                    if (active) ObsidianColors.ElectricBlue else ObsidianColors.Border,
                    label = "step_dot"
                )
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(if (active) 28.dp else 10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboarding_step"
        ) { currentStep ->
            when (currentStep) {
                0 -> WelcomeStep()
                1 -> QuickSetupStep(
                    hasUsageAccess = hasUsageAccess,
                    hasNotificationAccess = hasNotificationAccess,
                    isIgnoringBatteryOpt = isIgnoringBatteryOpt,
                    onAllowUsageAccess = onAllowUsageAccess,
                    onAllowNotifications = onAllowNotifications,
                    onDisableBatteryOpt = onDisableBatteryOpt
                )
                else -> ReadyStep(
                    hasUsageAccess = hasUsageAccess,
                    hasNotificationAccess = hasNotificationAccess
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        when (step) {
            0 -> {
                Button(
                    onClick = { step = 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.ElectricBlue)
                ) {
                    Text("Get Started", style = MaterialTheme.typography.titleSmall)
                }
            }
            1 -> {
                Button(
                    onClick = { step = 2 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.ElectricBlue)
                ) {
                    Text(
                        text = if (hasUsageAccess && hasNotificationAccess) "Continue" else "Continue Anyway",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                TextButton(onClick = { step = 0 }) {
                    Text("Back", color = ObsidianColors.TextSecondary)
                }
            }
            else -> {
                Button(
                    onClick = onFinishOnboarding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.Emerald)
                ) {
                    Text(
                        "Start Protecting",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFF022C22),
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(onClick = { step = 1 }) {
                    Text("Back", color = ObsidianColors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(ObsidianColors.Emerald.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = ObsidianColors.Emerald,
                modifier = Modifier.size(48.dp)
            )
        }
        Text(
            text = "Keep your privacy in check",
            style = MaterialTheme.typography.headlineSmall,
            color = ObsidianColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Privacy Watchdog watches for apps that wake up behind your back or ask for sensitive access like your camera, mic, or location—and lets you handle them in one tap.",
            style = MaterialTheme.typography.bodyMedium,
            color = ObsidianColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        ObsidianCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BulletLine("Works completely on your phone—no account needed.")
                BulletLine("Never reads your messages, photos, or notifications.")
                BulletLine("Gentle on battery, quiet when you're not using it.")
            }
        }
    }
}

@Composable
private fun QuickSetupStep(
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean,
    isIgnoringBatteryOpt: Boolean,
    onAllowUsageAccess: () -> Unit,
    onAllowNotifications: () -> Unit,
    onDisableBatteryOpt: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Quick setup",
            style = MaterialTheme.typography.headlineSmall,
            color = ObsidianColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Turn on these two permissions so Privacy Watchdog can spot background activity and alert you right away.",
            style = MaterialTheme.typography.bodyMedium,
            color = ObsidianColors.TextSecondary,
            textAlign = TextAlign.Center
        )

        SetupPermissionCard(
            icon = Icons.Rounded.Visibility,
            title = "Allow Usage Access",
            subtitle = "Helps spot apps waking up when you aren't using them.",
            granted = hasUsageAccess,
            buttonText = "Allow Usage Access",
            onClick = onAllowUsageAccess
        )

        SetupPermissionCard(
            icon = Icons.Rounded.NotificationsActive,
            title = "Allow Notifications",
            subtitle = "Lets you see alerts with a 1-tap Manage App button.",
            granted = hasNotificationAccess,
            buttonText = "Allow Notifications",
            onClick = onAllowNotifications
        )

        // Optional Battery shortcut
        ObsidianCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = if (isIgnoringBatteryOpt) ObsidianColors.Emerald.copy(alpha = 0.5f) else ObsidianColors.Border
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isIgnoringBatteryOpt) Icons.Rounded.CheckCircle else Icons.Rounded.BatteryChargingFull,
                    contentDescription = null,
                    tint = if (isIgnoringBatteryOpt) ObsidianColors.Emerald else ObsidianColors.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isIgnoringBatteryOpt) "Battery Unrestricted" else "Disable Battery Optimization (Optional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = ObsidianColors.TextPrimary
                    )
                    Text(
                        text = "Helps keep protection running reliably overnight.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ObsidianColors.TextSecondary
                    )
                }
                if (!isIgnoringBatteryOpt) {
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(onClick = onDisableBatteryOpt) {
                        Text("Open")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadyStep(
    hasUsageAccess: Boolean,
    hasNotificationAccess: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(ObsidianColors.Emerald.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = ObsidianColors.Emerald,
                modifier = Modifier.size(48.dp)
            )
        }
        Text(
            text = "You're all set!",
            style = MaterialTheme.typography.headlineSmall,
            color = ObsidianColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (hasUsageAccess && hasNotificationAccess) {
                "Everything is ready. Tap Start Protecting to begin watching your phone quietly in the background."
            } else {
                "You can start now and finish turning on any skipped permission anytime from the Dashboard."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = ObsidianColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        ObsidianCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Smart Alert & 1-Tap Action is on",
                    style = MaterialTheme.typography.titleSmall,
                    color = ObsidianColors.Emerald
                )
                Text(
                    text = "When an app behaves unexpectedly, you'll get a clear alert with a Manage App button to stop it or update its permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun SetupPermissionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonText: String,
    onClick: () -> Unit
) {
    ObsidianCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (granted) ObsidianColors.Emerald.copy(alpha = 0.55f) else ObsidianColors.Border
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) ObsidianColors.Emerald else ObsidianColors.ElectricBlue,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = ObsidianColors.TextPrimary)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ObsidianColors.TextSecondary)
                }
            }
            if (!granted) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ObsidianColors.ElectricBlue)
                ) {
                    Text(buttonText)
                }
            }
        }
    }
}

@Composable
private fun BulletLine(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = ObsidianColors.Emerald,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = ObsidianColors.TextPrimary)
    }
}
