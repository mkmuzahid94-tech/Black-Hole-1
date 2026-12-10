package com.example.ui.screens.backup

import android.content.Intent
import android.net.Uri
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
import com.example.data.local.CloudFolderEntity
import com.example.data.preferences.UserPreferencesState
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils

@Composable
fun AutoBackupScreen(
    preferences: UserPreferencesState,
    folders: List<CloudFolderEntity>,
    completedCount: Int,
    failedCount: Int,
    pendingCount: Int,
    onUpdateConfig: (enabled: Boolean, freqHours: Int, wifiOnly: Boolean, chargingOnly: Boolean) -> Unit,
    onUpdateTypes: (images: Boolean, videos: Boolean, docs: Boolean, other: Boolean) -> Unit,
    onSetDestinationFolder: (Long) -> Unit,
    onAddSourceFolder: (String) -> Unit,
    onRemoveSourceFolder: (String) -> Unit,
    onRunNow: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalBlackHoleColors.current
    var destExpanded by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onAddSourceFolder(uri.toString())
        }
    }

    val destFolder = folders.firstOrNull { it.id == preferences.backupDestinationFolderId }
        ?: folders.firstOrNull()

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Auto Backup",
                subtitle = "WorkManager scheduled backup",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item {
                GlassSurface(highlightBorder = true) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Enable Auto Backup", style = MaterialTheme.typography.titleMedium)
                            Text("Never deletes source device files automatically.", style = MaterialTheme.typography.bodySmall, color = ext.success)
                        }
                        Switch(
                            checked = preferences.autoBackupEnabled,
                            onCheckedChange = {
                                onUpdateConfig(it, preferences.backupFrequencyHours, preferences.backupWifiOnly, preferences.backupChargingOnly)
                            }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Backed Up", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$completedCount", style = MaterialTheme.typography.titleLarge)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Pending", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$pendingCount", style = MaterialTheme.typography.titleLarge)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Failed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$failedCount", style = MaterialTheme.typography.titleLarge, color = if (failedCount > 0) ext.error else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Last Backup: ${FileCategoryUtils.formatTimestamp(preferences.lastBackupEpochMs)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Next Scheduled: ${if (preferences.autoBackupEnabled) FileCategoryUtils.formatTimestamp(preferences.nextBackupEpochMs) else "Not scheduled"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    BlackHolePrimaryButton(
                        text = "Back Up Now",
                        onClick = onRunNow,
                        icon = Icons.Outlined.Backup,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                GlassSurface {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Source Device Folders (SAF)", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { folderPicker.launch(null) }) { Text("Add Folder") }
                    }
                    if (preferences.backupSourceFolderUris.isEmpty()) {
                        Text("No source folders selected yet. Tap Add Folder to choose device directories via Storage Access Framework.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        preferences.backupSourceFolderUris.forEach { uriStr ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(Uri.parse(uriStr).lastPathSegment ?: uriStr, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onRemoveSourceFolder(uriStr) }) {
                                    Icon(Icons.Outlined.Close, "Remove folder")
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("Cloud Destination Folder", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Box {
                        OutlinedTextField(
                            value = destFolder?.name ?: "Select destination",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(Modifier.matchParentSize().clickable { destExpanded = true })
                        DropdownMenu(expanded = destExpanded, onDismissRequest = { destExpanded = false }) {
                            folders.forEach { f ->
                                DropdownMenuItem(
                                    text = { Text(f.name) },
                                    onClick = {
                                        onSetDestinationFolder(f.id)
                                        destExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                GlassSurface {
                    Text("Backup Conditions & Frequency", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Wi-Fi Only", preferences.backupWifiOnly) {
                        onUpdateConfig(preferences.autoBackupEnabled, preferences.backupFrequencyHours, it, preferences.backupChargingOnly)
                    }
                    ToggleRow("Charging Only", preferences.backupChargingOnly) {
                        onUpdateConfig(preferences.autoBackupEnabled, preferences.backupFrequencyHours, preferences.backupWifiOnly, it)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Frequency", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(6 to "6h", 12 to "12h", 24 to "24h").forEach { (h, label) ->
                            FilterChip(
                                selected = preferences.backupFrequencyHours == h,
                                onClick = {
                                    onUpdateConfig(preferences.autoBackupEnabled, h, preferences.backupWifiOnly, preferences.backupChargingOnly)
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            item {
                GlassSurface {
                    Text("Included File Types", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Images", preferences.backupIncludeImages) {
                        onUpdateTypes(it, preferences.backupIncludeVideos, preferences.backupIncludeDocs, preferences.backupIncludeOther)
                    }
                    ToggleRow("Videos", preferences.backupIncludeVideos) {
                        onUpdateTypes(preferences.backupIncludeImages, it, preferences.backupIncludeDocs, preferences.backupIncludeOther)
                    }
                    ToggleRow("Documents", preferences.backupIncludeDocs) {
                        onUpdateTypes(preferences.backupIncludeImages, preferences.backupIncludeVideos, it, preferences.backupIncludeOther)
                    }
                    ToggleRow("Other File Types", preferences.backupIncludeOther) {
                        onUpdateTypes(preferences.backupIncludeImages, preferences.backupIncludeVideos, preferences.backupIncludeDocs, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
