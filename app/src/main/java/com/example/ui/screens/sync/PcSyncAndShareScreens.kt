package com.example.ui.screens.sync

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.local.CloudFileEntity
import com.example.data.local.PairedDeviceEntity
import com.example.data.local.ShareRecordEntity
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.ui.theme.MyBlackHoleTheme
import com.example.ui.theme.ThemeMode
import com.example.util.FileCategoryUtils
import java.io.File

@Composable
fun PcSyncScreen(
    pairedDevices: List<PairedDeviceEntity>,
    onBack: () -> Unit
) {
    val ext = LocalBlackHoleColors.current
    var conflictPolicy by remember { mutableStateOf("KEEP_BOTH") }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "PC Folder Sync",
                subtitle = "Windows Desktop Architecture",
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
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                GlassSurface(highlightBorder = true) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.Computer, null, tint = MaterialTheme.colorScheme.primary)
                            Text("Windows Companion Sync", style = MaterialTheme.typography.titleMedium)
                        }
                        StatusBadge("Coming Soon", ext.warning)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Desktop folder synchronization requires the My Black Hole Windows desktop client or relay service. No active desktop endpoint is simulated in this mobile release.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                GlassSurface {
                    Text("Connection Status", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Status: Waiting for desktop companion release",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Conflict Handling Preference", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("KEEP_BOTH" to "Keep Both", "NEWER_WINS" to "Newer Wins", "SKIP" to "Skip").forEach { (k, label) ->
                            FilterChip(selected = conflictPolicy == k, onClick = { conflictPolicy = k }, label = { Text(label) })
                        }
                    }
                }
            }

            item {
                EmptyStatePanel(
                    title = "No Paired Windows PCs",
                    message = "Once the Windows desktop client is connected, paired devices, synced folders, pause/resume controls, and transfer progress will appear here.",
                    icon = Icons.Outlined.Devices
                )
            }
        }
    }
}

@Composable
fun ShareManagementScreen(
    files: List<CloudFileEntity>,
    shareRecords: List<ShareRecordEntity>,
    isShareBackendConfigured: Boolean,
    isCreatingExternalShare: Boolean = false,
    onRecordShare: (CloudFileEntity, String) -> Unit,
    onCreateExternalShare: (CloudFileEntity, Int, String?) -> Unit = { _, _, _ -> },
    onRevokeShare: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ext = LocalBlackHoleColors.current
    var selectedFile by remember(files) { mutableStateOf(files.firstOrNull()) }
    var fileMenuOpen by remember { mutableStateOf(false) }
    var expiryHours by remember { mutableIntStateOf(24) }
    var optionalPassword by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Share Management",
                subtitle = "Android Sheet, Telegram & Link Control",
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
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                GlassSurface(highlightBorder = true) {
                    Text("Select File to Share", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Box {
                        OutlinedTextField(
                            value = selectedFile?.name ?: "No files indexed",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Choose file") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(expanded = fileMenuOpen, onDismissRequest = { fileMenuOpen = false }) {
                            files.forEach { file ->
                                DropdownMenuItem(
                                    text = { Text(file.name) },
                                    onClick = { selectedFile = file; fileMenuOpen = false }
                                )
                            }
                        }
                        if (files.isNotEmpty()) {
                            Surface(
                                color = androidx.compose.ui.graphics.Color.Transparent,
                                modifier = Modifier.matchParentSize(),
                                onClick = { fileMenuOpen = true }
                            ) {}
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    BlackHolePrimaryButton(
                        text = "Share via Android Share Sheet",
                        enabled = selectedFile != null,
                        icon = Icons.Outlined.Share,
                        onClick = {
                            val f = selectedFile ?: return@BlackHolePrimaryButton
                            val cached = f.localCachePath?.let { File(it) }?.takeIf { it.exists() }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                if (cached != null) {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cached)
                                    type = f.mimeType
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                } else {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "My Black Hole file: ${f.name} (${FileCategoryUtils.formatBytes(f.sizeBytes)})"
                                    )
                                }
                            }
                            context.startActivity(Intent.createChooser(intent, "Share ${f.name}"))
                            onRecordShare(f, "ANDROID_SHEET")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_android_sheet_button")
                    )

                    Spacer(Modifier.height(8.dp))
                    BlackHoleSecondaryButton(
                        text = "Share via Telegram App",
                        enabled = selectedFile != null,
                        icon = Icons.AutoMirrored.Outlined.Send,
                        onClick = {
                            val f = selectedFile ?: return@BlackHoleSecondaryButton
                            val cached = f.localCachePath?.let { File(it) }?.takeIf { it.exists() }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                setPackage("org.telegram.messenger")
                                if (cached != null) {
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cached)
                                    type = f.mimeType
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, f.name)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                } else {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "${f.name} (${FileCategoryUtils.formatBytes(f.sizeBytes)}) • Channel ${f.telegramChannelId} • Msg #${f.telegramMessageId}"
                                    )
                                }
                            }
                            runCatching { context.startActivity(intent) }
                                .onFailure {
                                    context.startActivity(Intent.createChooser(intent.setPackage(null), "Share to Telegram"))
                                }
                            onRecordShare(f, "TELEGRAM")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_telegram_button")
                    )
                }
            }

            item {
                GlassSurface {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("External Downloadable Links", style = MaterialTheme.typography.titleMedium)
                        StatusBadge(
                            text = if (isShareBackendConfigured) "Backend Active" else "Disabled",
                            color = if (isShareBackendConfigured) ext.success else ext.warning
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (isShareBackendConfigured) {
                            "Share backend is connected. Generate expiring HTTP download links with optional password protection and revocation."
                        } else {
                            "No external share backend server is configured (SHARE_BACKEND_BASE_URL is optional and currently empty). External link generation stays disabled until a real backend URL is configured in Secrets, while Android Share Sheet and Telegram sharing remain active."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Expiration Window",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isShareBackendConfigured) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(24 to "24h", 168 to "7d", 720 to "30d").forEach { (hours, label) ->
                            FilterChip(
                                selected = expiryHours == hours,
                                onClick = { expiryHours = hours },
                                enabled = isShareBackendConfigured && !isCreatingExternalShare,
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = optionalPassword,
                        onValueChange = { optionalPassword = it },
                        enabled = isShareBackendConfigured && !isCreatingExternalShare,
                        label = { Text("Optional Link Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("external_link_password_input")
                    )

                    Spacer(Modifier.height(10.dp))
                    BlackHoleSecondaryButton(
                        text = when {
                            isCreatingExternalShare -> "Creating External Link..."
                            isShareBackendConfigured -> "Create External Download Link"
                            else -> "External Link Disabled (No Backend)"
                        },
                        onClick = {
                            val file = selectedFile ?: return@BlackHoleSecondaryButton
                            onCreateExternalShare(file, expiryHours, optionalPassword.takeIf { it.isNotBlank() })
                            optionalPassword = ""
                        },
                        enabled = isShareBackendConfigured && selectedFile != null && !isCreatingExternalShare,
                        icon = Icons.Outlined.Link,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_external_link_button")
                    )
                }
            }

            item { Text("Share Audit History", style = MaterialTheme.typography.titleMedium) }
            if (shareRecords.isEmpty()) {
                item {
                    EmptyStatePanel(
                        title = "No Share Records",
                        message = "Files shared through Android Share Sheet or Telegram appear here.",
                        icon = Icons.Outlined.Share
                    )
                }
            } else {
                items(shareRecords, key = { it.id }) { rec ->
                    GlassSurface(contentPadding = PaddingValues(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(rec.fileName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${rec.shareType} • ${FileCategoryUtils.formatTimestamp(rec.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!rec.shareUrl.isNullOrBlank()) {
                                    Text(
                                        rec.shareUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!rec.shareUrl.isNullOrBlank() && !rec.isRevoked) {
                                    IconButton(
                                        onClick = { clipboard.setText(AnnotatedString(rec.shareUrl)) }
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy share link")
                                    }
                                }
                                if (rec.isRevoked) {
                                    StatusBadge("Revoked", ext.error)
                                } else {
                                    TextButton(onClick = { onRevokeShare(rec.id) }) { Text("Revoke") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ShareManagementScreenDisabledBackendPreview() {
    MyBlackHoleTheme(themeMode = ThemeMode.DARK) {
        ShareManagementScreen(
            files = listOf(
                CloudFileEntity(
                    id = 1L,
                    folderId = 1L,
                    name = "nebula_capture.png",
                    mimeType = "image/png",
                    category = "IMAGES",
                    sizeBytes = 2_450_000L
                )
            ),
            shareRecords = emptyList(),
            isShareBackendConfigured = false,
            onRecordShare = { _, _ -> },
            onRevokeShare = {},
            onBack = {}
        )
    }
}
