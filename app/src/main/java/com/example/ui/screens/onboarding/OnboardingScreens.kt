package com.example.ui.screens.onboarding

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.ui.theme.LocalStrings
import com.example.util.NotificationHelper
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val ext = LocalBlackHoleColors.current
    val strings = LocalStrings.current
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
        delay(1200)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        ext.obsidianCanvas
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(450)) + scaleIn(initialScale = 0.88f, animationSpec = tween(450))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.padding(32.dp)
            ) {
                OrbitalBrandLogo(size = 118.dp, animateOrbit = true)
                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .width(120.dp)
                        .height(3.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
fun WelcomeScreen(
    onGetStarted: () -> Unit
) {
    val strings = LocalStrings.current
    var showLearnMore by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(16.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            OrbitalBrandLogo(size = 104.dp)
            Spacer(Modifier.height(22.dp))
            Text(
                text = strings.welcomeTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = strings.welcomeSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))

            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                highlightBorder = true
            ) {
                HighlightItem(
                    icon = Icons.Outlined.CloudUpload,
                    title = strings.highlightCloud,
                    subtitle = "Direct Telegram MTProto 2.0 protocol using your own account."
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                HighlightItem(
                    icon = Icons.Outlined.AccountTree,
                    title = strings.highlightOrganize,
                    subtitle = "Cloud folders, albums, favorites, and an encrypted local vault."
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                HighlightItem(
                    icon = Icons.Outlined.Devices,
                    title = strings.highlightAccess,
                    subtitle = "Portable cloud manifest index for cross-device recovery."
                )
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BlackHolePrimaryButton(
                text = strings.getStarted,
                onClick = onGetStarted,
                icon = Icons.Outlined.ArrowForward,
                testTag = "welcome_get_started",
                modifier = Modifier.fillMaxWidth()
            )
            BlackHoleSecondaryButton(
                text = strings.learnMore,
                onClick = { showLearnMore = true },
                icon = Icons.Outlined.Info,
                testTag = "welcome_learn_more",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showLearnMore) {
        AlertDialog(
            onDismissRequest = { showLearnMore = false },
            title = { Text("Architecture Overview") },
            text = {
                Text(
                    "My Black Hole connects directly to Telegram via MTProto 2.0 using your own account and private channels—never through a third-party bot proxy.\n\n" +
                        "Account limits apply per Telegram policy (typically up to 2 GB per file for standard accounts and 4 GB for Premium). Your Private Vault remains strictly on-device with Android Keystore AES-256-GCM encryption."
                )
            },
            confirmButton = {
                TextButton(onClick = { showLearnMore = false }) {
                    Text("Got it")
                }
            }
        )
    }
}

@Composable
private fun HighlightItem(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PermissionsScreen(
    onContinue: () -> Unit,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val ext = LocalBlackHoleColors.current

    var notifGranted by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = strings.permissionsTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = strings.permissionsSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            PermissionCard(
                icon = Icons.Outlined.PhotoLibrary,
                title = "Photos & Videos Access",
                description = "Uses Android Photo Picker with zero broad storage permissions. You select only the media you choose to upload or vault.",
                status = "Zero-Permission Ready",
                statusColor = ext.success
            )

            PermissionCard(
                icon = Icons.Outlined.FolderOpen,
                title = "Document & Folder Access (SAF)",
                description = "Uses Android Storage Access Framework when importing documents or choosing folders for Auto Backup.",
                status = "On-Demand SAF",
                statusColor = ext.success
            )

            PermissionCard(
                icon = Icons.Outlined.NotificationsActive,
                title = "Transfer & Backup Notifications",
                description = "Displays real-time upload, download, and WorkManager Auto Backup progress alerts.",
                status = if (notifGranted) "Granted" else "Optional",
                statusColor = if (notifGranted) ext.success else ext.warning,
                actionLabel = if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "Allow" else null,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            )

            PermissionCard(
                icon = Icons.Outlined.BatteryChargingFull,
                title = "Background Backup Reliability",
                description = "WorkManager respects battery optimization. You can optionally allow unrestricted background activity in system settings.",
                status = "System Managed",
                statusColor = MaterialTheme.colorScheme.primary,
                actionLabel = "System Settings",
                onAction = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        )
                    }
                }
            )

            Spacer(Modifier.height(12.dp))

            BlackHolePrimaryButton(
                text = strings.continueLabel,
                onClick = onContinue,
                testTag = "permissions_continue",
                modifier = Modifier.fillMaxWidth()
            )
            BlackHoleSecondaryButton(
                text = strings.skipForNow,
                onClick = onSkip,
                testTag = "permissions_skip",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    status: String,
    statusColor: androidx.compose.ui.graphics.Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    GlassSurface(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            StatusBadge(text = status, color = statusColor)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(actionLabel)
            }
        }
    }
}
