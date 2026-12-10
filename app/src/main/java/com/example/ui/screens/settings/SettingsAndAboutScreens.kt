package com.example.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.UserAccountEntity
import com.example.data.preferences.UserPreferencesState
import com.example.telegram.TelegramConfig
import com.example.ui.components.*
import com.example.ui.theme.AccentOption
import com.example.ui.theme.LocalBlackHoleColors
import com.example.ui.theme.ThemeMode
import com.example.util.FileCategoryUtils
import com.example.util.NotificationHelper

@Composable
fun SettingsScreen(
    account: UserAccountEntity?,
    preferences: UserPreferencesState,
    localCacheBytes: Long,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetAccent: (AccentOption) -> Unit,
    onSetAnimations: (Boolean) -> Unit,
    onSetLanguage: (String) -> Unit,
    onClearCache: () -> Unit,
    onSetAppLock: (Boolean) -> Unit,
    onSetBiometric: (Boolean) -> Unit,
    onSetFaceGrouping: (Boolean) -> Unit,
    onSetWifiOnlyUpload: (Boolean) -> Unit,
    onSetUploadConcurrency: (Int) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenAutoBackup: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAbout: () -> Unit,
    onBack: () -> Unit
) {
    val ext = LocalBlackHoleColors.current

    Scaffold(
        topBar = { TopBarHeader(title = "Settings", onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Account
            item {
                GlassSurface(onClick = onOpenAccount) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("Account", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (account?.isConnected == true) "${account.firstName} (${account.phoneNumber})" else "Not connected to Telegram",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            if (account?.isConnected == true) "Connected" else "Offline",
                            if (account?.isConnected == true) ext.success else ext.warning
                        )
                    }
                }
            }

            // Appearance
            item {
                GlassSurface {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Text("Theme Mode", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light", ThemeMode.SYSTEM to "System").forEach { (mode, label) ->
                            FilterChip(selected = preferences.themeMode == mode, onClick = { onSetThemeMode(mode) }, label = { Text(label) })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Accent Color", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AccentOption.entries.forEach { acc ->
                            FilterChip(
                                selected = preferences.accentOption == acc,
                                onClick = { onSetAccent(acc) },
                                label = { Text(acc.label.substringBefore(" ")) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow("Orbital & UI Animations", preferences.animationsEnabled, onSetAnimations)
                }
            }

            // Language
            item {
                GlassSurface {
                    Text("Language", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = preferences.languageCode == "en", onClick = { onSetLanguage("en") }, label = { Text("English") })
                        FilterChip(selected = preferences.languageCode == "bn", onClick = { onSetLanguage("bn") }, label = { Text("বাংলা") })
                    }
                }
            }

            // Storage & Cache
            item {
                GlassSurface {
                    Text("Storage & Cache", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Local Cache & Downloads: ${FileCategoryUtils.formatBytes(localCacheBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Download Location: ${preferences.downloadLocationLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    BlackHoleSecondaryButton("Clear Thumbnail & Preview Cache", onClick = onClearCache, icon = Icons.Outlined.CleaningServices, modifier = Modifier.fillMaxWidth())
                }
            }

            // Backup & Privacy
            item {
                GlassSurface {
                    Text("Backup, Vault & Privacy", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    ListItem(
                        headlineContent = { Text("Auto Backup Preferences") },
                        supportingContent = { Text(if (preferences.autoBackupEnabled) "Active every ${preferences.backupFrequencyHours}h" else "Disabled") },
                        leadingContent = { Icon(Icons.Outlined.Backup, null) },
                        trailingContent = { Icon(Icons.Outlined.ChevronRight, null) },
                        modifier = Modifier.clickable(onClick = onOpenAutoBackup)
                    )
                    ListItem(
                        headlineContent = { Text("Private Vault Settings") },
                        leadingContent = { Icon(Icons.Outlined.Lock, null) },
                        trailingContent = { Icon(Icons.Outlined.ChevronRight, null) },
                        modifier = Modifier.clickable(onClick = onOpenVault)
                    )
                    SettingSwitchRow("App Lock on Launch", preferences.appLockEnabled, onSetAppLock)
                    SettingSwitchRow("Biometric Vault Unlock", preferences.biometricEnabled, onSetBiometric)
                    SettingSwitchRow("On-Device Face Grouping", preferences.faceGroupingEnabled, onSetFaceGrouping)
                }
            }

            // Notifications & Advanced
            item {
                GlassSurface {
                    Text("Network & Advanced", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    ListItem(
                        headlineContent = { Text("Notification Preferences") },
                        leadingContent = { Icon(Icons.Outlined.Notifications, null) },
                        trailingContent = { Icon(Icons.Outlined.ChevronRight, null) },
                        modifier = Modifier.clickable(onClick = onOpenNotifications)
                    )
                    SettingSwitchRow("Wi-Fi Only Uploads", preferences.wifiOnlyUpload, onSetWifiOnlyUpload)
                    Spacer(Modifier.height(6.dp))
                    Text("Upload Concurrency (${preferences.uploadConcurrency} stream(s))", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3).forEach { count ->
                            FilterChip(selected = preferences.uploadConcurrency == count, onClick = { onSetUploadConcurrency(count) }, label = { Text("$count") })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Diagnostics • MTProto API Configured: ${if (TelegramConfig.isApiConfigured()) "Yes" else "Pending Secrets"} • Share Backend: ${if (TelegramConfig.isShareBackendConfigured()) "Active" else "Not Configured"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // About
            item {
                GlassSurface(onClick = onOpenAbout) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("About My Black Hole", style = MaterialTheme.typography.titleMedium)
                            Text("Version ${BuildConfig.VERSION_NAME} • Architecture & Licenses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Outlined.ChevronRight, null)
                    }
                }
            }
        }
    }
}

@Composable
fun AccountDetailsScreen(
    account: UserAccountEntity?,
    onConnectTelegram: () -> Unit,
    onDisconnectTelegram: () -> Unit,
    onBack: () -> Unit
) {
    val ext = LocalBlackHoleColors.current
    var showDisconnectConfirm by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopBarHeader(title = "Account Details", onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassSurface(highlightBorder = true) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Telegram MTProto Session", style = MaterialTheme.typography.titleMedium)
                    StatusBadge(
                        if (account?.isConnected == true) "Connected" else "Disconnected",
                        if (account?.isConnected == true) ext.success else ext.warning
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (account?.isConnected == true) {
                    Text("User: ${account.firstName} ${account.lastName}", style = MaterialTheme.typography.bodyLarge)
                    Text("Phone: ${account.phoneNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("User ID: ${account.telegramUserId} • Home DC: ${account.dcId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Account Tier: ${if (account.isPremium) "Telegram Premium (up to 4 GB/file)" else "Standard (up to 2 GB/file)"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("No active Telegram MTProto session stored on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            GlassSurface {
                Text("Session Security & Revocation", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Your MTProto authorization key is encrypted at rest using Android Keystore AES-256-GCM. You can also revoke active sessions anytime from Telegram Settings > Devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (account?.isConnected == true) {
                BlackHoleSecondaryButton(
                    text = "Disconnect Telegram Session",
                    onClick = { showDisconnectConfirm = true },
                    icon = Icons.Outlined.Logout,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                BlackHolePrimaryButton(
                    text = "Connect Telegram Account",
                    onClick = onConnectTelegram,
                    icon = Icons.Outlined.Link,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showDisconnectConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectConfirm = false },
            title = { Text("Disconnect Telegram?") },
            text = { Text("This invokes auth.logOut and deletes your encrypted local MTProto session key. Your Private Vault remains intact on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    onDisconnectTelegram()
                    showDisconnectConfirm = false
                }) { Text("Disconnect", color = ext.error) }
            },
            dismissButton = { TextButton(onClick = { showDisconnectConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(topBar = { TopBarHeader(title = "About", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassSurface(highlightBorder = true) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        OrbitalBrandLogo(size = 84.dp, animateOrbit = false)
                        Spacer(Modifier.height(10.dp))
                        Text("My Black Hole", style = MaterialTheme.typography.titleLarge)
                        Text("Version ${BuildConfig.VERSION_NAME} • Personal Digital Universe", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                GlassSurface {
                    Text("Privacy Policy & Data Handling", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "My Black Hole connects directly to Telegram via MTProto using your own credentials. Private Vault files are encrypted locally via Android Keystore and never transmitted. On-device face grouping runs strictly locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                GlassSurface {
                    Text("Open-Source Licenses", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Built with Kotlin, Jetpack Compose, Material 3, AndroidX Room, DataStore, WorkManager, Media3 ExoPlayer, Coil, Biometric, and OkHttp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    preferences: UserPreferencesState,
    onUpdateNotifications: (upload: Boolean, download: Boolean, backup: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    Scaffold(topBar = { TopBarHeader(title = "Notifications", onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                GlassSurface(highlightBorder = true) {
                    Text("System Permission Needed", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Grant notification permission to see live upload, download, and Auto Backup progress.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    BlackHolePrimaryButton("Allow Notifications", onClick = { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth())
                }
            }

            GlassSurface {
                SettingSwitchRow("Upload Notifications", preferences.uploadNotifications) {
                    onUpdateNotifications(it, preferences.downloadNotifications, preferences.backupNotifications)
                }
                SettingSwitchRow("Download Notifications", preferences.downloadNotifications) {
                    onUpdateNotifications(preferences.uploadNotifications, it, preferences.backupNotifications)
                }
                SettingSwitchRow("Auto Backup Notifications", preferences.backupNotifications) {
                    onUpdateNotifications(preferences.uploadNotifications, preferences.downloadNotifications, it)
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
