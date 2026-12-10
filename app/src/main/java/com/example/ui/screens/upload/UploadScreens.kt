package com.example.ui.screens.upload

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CloudFolderEntity
import com.example.data.local.UploadTaskEntity
import com.example.data.local.UserAccountEntity
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils

@Composable
fun UploadCenterScreen(
    account: UserAccountEntity?,
    folders: List<CloudFolderEntity>,
    uploadTasks: List<UploadTaskEntity>,
    isOnline: Boolean,
    wifiOnlyDefault: Boolean,
    onEnqueueUploads: (List<Uri>, Long, Boolean) -> Unit,
    onOpenQueue: () -> Unit,
    onConnectTelegram: () -> Unit,
    onBack: () -> Unit
) {
    val ext = LocalBlackHoleColors.current
    var selectedFolderId by remember(folders) { mutableStateOf(folders.firstOrNull()?.id ?: 0L) }
    var wifiOnly by remember { mutableStateOf(wifiOnlyDefault) }
    var folderMenuExpanded by remember { mutableStateOf(false) }

    val selectedFolder = folders.firstOrNull { it.id == selectedFolderId }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(25)
    ) { uris ->
        if (uris.isNotEmpty() && selectedFolderId != 0L) {
            onEnqueueUploads(uris, selectedFolderId, wifiOnly)
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty() && selectedFolderId != 0L) {
            onEnqueueUploads(uris, selectedFolderId, wifiOnly)
        }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Upload Center",
                subtitle = "Direct MTProto chunked upload",
                onBack = onBack,
                actions = {
                    TextButton(onClick = onOpenQueue) {
                        Text("Queue (${uploadTasks.size})")
                    }
                }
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
            if (!isOnline) {
                item {
                    OfflineBanner(
                        title = "Offline",
                        subtitle = "Internet connection is required to stream uploads to Telegram Cloud."
                    )
                }
            }

            if (account?.isConnected != true) {
                item {
                    GlassSurface(highlightBorder = true) {
                        Text("Telegram Account Required", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Connect your Telegram account via MTProto to upload files into your private storage channels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        BlackHolePrimaryButton(
                            text = "Connect Telegram",
                            onClick = onConnectTelegram,
                            icon = Icons.Outlined.Link,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            item {
                GlassSurface {
                    Text("Destination Cloud Folder", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Box {
                        OutlinedTextField(
                            value = selectedFolder?.name ?: "Select folder",
                            onValueChange = {},
                            readOnly = true,
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Folder,
                                    null,
                                    tint = selectedFolder?.let { Color(it.colorHex) } ?: MaterialTheme.colorScheme.primary
                                )
                            },
                            trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(Modifier.matchParentSize().clickable { folderMenuExpanded = true })
                        DropdownMenu(expanded = folderMenuExpanded, onDismissRequest = { folderMenuExpanded = false }) {
                            folders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text(folder.name) },
                                    onClick = {
                                        selectedFolderId = folder.id
                                        folderMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Wi-Fi Only Scheduling", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Pause queued transfers when on metered mobile data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
                    }
                }
            }

            item {
                GlassSurface(highlightBorder = true) {
                    Text("Select Files to Upload", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Supports Images, Videos, PDF, DOC/DOCX, XLS/XLSX, PPT/PPTX, ZIP, APK, MP3, MP4 and more. Duplicate SHA-256 checksums are automatically flagged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    BlackHolePrimaryButton(
                        text = "Pick Photos & Videos",
                        onClick = {
                            mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        icon = Icons.Outlined.PhotoLibrary,
                        testTag = "upload_pick_media_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    BlackHoleSecondaryButton(
                        text = "Pick Documents, Audio, Archives, APKs",
                        onClick = { documentPicker.launch(arrayOf("*/*")) },
                        icon = Icons.Outlined.AttachFile,
                        testTag = "upload_pick_docs_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                GlassSurface {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Info, null, tint = ext.warning)
                        Text(
                            text = "Telegram MTProto File Limits: Free accounts support up to 2 GB per file and Premium accounts up to 4 GB per file, subject to Telegram policy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (uploadTasks.isNotEmpty()) {
                item {
                    SectionHeaderRow(
                        title = "Recent Queue Items",
                        actionLabel = "Full Queue",
                        onAction = onOpenQueue
                    )
                }
                items(uploadTasks.take(5), key = { it.id }) { task ->
                    UploadTaskCard(task = task, onPause = {}, onResumeOrRetry = {}, onCancel = {}, compact = true)
                }
            }
        }
    }
}

@Composable
fun UploadQueueScreen(
    uploadTasks: List<UploadTaskEntity>,
    onPause: (Long) -> Unit,
    onResumeOrRetry: (Long) -> Unit,
    onCancel: (Long) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Upload Queue",
                subtitle = "${uploadTasks.size} transfer(s)",
                onBack = onBack
            )
        }
    ) { padding ->
        if (uploadTasks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {
                EmptyStatePanel(
                    title = "Upload Queue Empty",
                    message = "Select photos, videos, or documents in the Upload Center to queue MTProto transfers.",
                    icon = Icons.Outlined.CloudUpload
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(uploadTasks, key = { it.id }) { task ->
                    UploadTaskCard(
                        task = task,
                        onPause = { onPause(task.id) },
                        onResumeOrRetry = { onResumeOrRetry(task.id) },
                        onCancel = { onCancel(task.id) },
                        compact = false
                    )
                }
            }
        }
    }
}

@Composable
fun UploadTaskCard(
    task: UploadTaskEntity,
    onPause: () -> Unit,
    onResumeOrRetry: () -> Unit,
    onCancel: () -> Unit,
    compact: Boolean
) {
    val ext = LocalBlackHoleColors.current
    val progress = if (task.fileSizeBytes > 0L) {
        (task.bytesUploaded.toFloat() / task.fileSizeBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val statusColor = when (task.status) {
        "COMPLETED" -> ext.success
        "FAILED" -> ext.error
        "PAUSED" -> ext.warning
        "CANCELLED" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }

    GlassSurface(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(task.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${task.mimeType} • To ${task.destinationFolderName} • ${FileCategoryUtils.formatBytes(task.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusBadge(text = task.status, color = statusColor)
        }

        if (task.status in listOf("UPLOADING", "QUEUED", "PAUSED")) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${FileCategoryUtils.formatBytes(task.bytesUploaded)} / ${FileCategoryUtils.formatBytes(task.fileSizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!task.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(task.errorMessage, style = MaterialTheme.typography.bodySmall, color = ext.error)
        }

        if (!compact && task.status != "COMPLETED" && task.status != "CANCELLED") {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (task.status == "UPLOADING") {
                    TextButton(onClick = onPause) { Text("Pause") }
                }
                if (task.status == "PAUSED" || task.status == "FAILED") {
                    TextButton(onClick = onResumeOrRetry) { Text(if (task.status == "FAILED") "Retry" else "Resume") }
                }
                TextButton(onClick = onCancel) { Text("Cancel", color = ext.error) }
            }
        }
    }
}
