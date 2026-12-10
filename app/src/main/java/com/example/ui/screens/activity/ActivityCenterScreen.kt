package com.example.ui.screens.activity

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ActivityLogEntity
import com.example.data.local.BackupTaskEntity
import com.example.data.local.DownloadTaskEntity
import com.example.data.local.UploadTaskEntity
import com.example.ui.components.*
import com.example.ui.screens.upload.UploadTaskCard
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils

@Composable
fun ActivityCenterScreen(
    uploadTasks: List<UploadTaskEntity>,
    downloadTasks: List<DownloadTaskEntity>,
    backupTasks: List<BackupTaskEntity>,
    activityLogs: List<ActivityLogEntity>,
    onPauseUpload: (Long) -> Unit,
    onRetryUpload: (Long) -> Unit,
    onCancelUpload: (Long) -> Unit,
    onClearLogs: () -> Unit
) {
    val sections = listOf("Uploading", "Downloading", "Completed", "Failed", "Backup History")
    var selectedTab by remember { mutableStateOf(0) }
    val ext = LocalBlackHoleColors.current

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Activity Center",
                subtitle = "Live transfers & audit log",
                actions = {
                    if (activityLogs.isNotEmpty()) {
                        IconButton(onClick = onClearLogs) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear history")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 16.dp,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                sections.forEachIndexed { idx, label ->
                    Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
                }
            }

            when (selectedTab) {
                0 -> {
                    val activeUploads = uploadTasks.filter { it.status in listOf("QUEUED", "UPLOADING", "PAUSED") }
                    if (activeUploads.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStatePanel(title = "No Active Uploads", message = "Files queued for Telegram MTProto upload appear here.", icon = Icons.Outlined.CloudUpload)
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(activeUploads, key = { it.id }) { task ->
                                UploadTaskCard(
                                    task = task,
                                    onPause = { onPauseUpload(task.id) },
                                    onResumeOrRetry = { onRetryUpload(task.id) },
                                    onCancel = { onCancelUpload(task.id) },
                                    compact = false
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (downloadTasks.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStatePanel(title = "No Downloads", message = "Files downloaded from Telegram channels appear here.", icon = Icons.Outlined.CloudDownload)
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(downloadTasks, key = { it.id }) { dl ->
                                val pct = if (dl.fileSizeBytes > 0) (dl.bytesDownloaded.toFloat() / dl.fileSizeBytes).coerceIn(0f, 1f) else 0f
                                GlassSurface(contentPadding = PaddingValues(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(dl.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${FileCategoryUtils.formatBytes(dl.fileSizeBytes)} • ${FileCategoryUtils.formatTimestamp(dl.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        StatusBadge(dl.status, if (dl.status == "COMPLETED") ext.success else if (dl.status == "FAILED") ext.error else MaterialTheme.colorScheme.primary)
                                    }
                                    if (dl.status == "DOWNLOADING") {
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                                    }
                                    if (!dl.errorMessage.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(dl.errorMessage, style = MaterialTheme.typography.bodySmall, color = ext.error)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val completed = activityLogs.filter { it.status == "COMPLETED" }
                    ActivityLogList(completed, "No Completed Operations", "Completed uploads, downloads, and vault imports appear here.")
                }

                3 -> {
                    val failedUploads = uploadTasks.filter { it.status == "FAILED" }
                    val failedLogs = activityLogs.filter { it.status == "FAILED" }
                    if (failedUploads.isEmpty() && failedLogs.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStatePanel(title = "No Failed Transfers", message = "All recent operations finished cleanly.", icon = Icons.Outlined.CheckCircleOutline)
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(failedUploads, key = { "fu_${it.id}" }) { task ->
                                UploadTaskCard(
                                    task = task,
                                    onPause = {},
                                    onResumeOrRetry = { onRetryUpload(task.id) },
                                    onCancel = { onCancelUpload(task.id) },
                                    compact = false
                                )
                            }
                            items(failedLogs, key = { "fl_${it.id}" }) { log ->
                                ActivityLogRow(log)
                            }
                        }
                    }
                }

                4 -> {
                    if (backupTasks.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStatePanel(title = "No Backup History", message = "Configure Auto Backup to monitor scheduled WorkManager runs.", icon = Icons.Outlined.Backup)
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(backupTasks, key = { it.id }) { item ->
                                GlassSurface(contentPadding = PaddingValues(14.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${FileCategoryUtils.formatBytes(item.fileSizeBytes)} • ${FileCategoryUtils.formatTimestamp(item.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        StatusBadge(item.status, if (item.status == "COMPLETED") ext.success else if (item.status == "FAILED") ext.error else ext.warning)
                                    }
                                    if (!item.errorMessage.isNullOrBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = ext.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityLogList(logs: List<ActivityLogEntity>, emptyTitle: String, emptyMsg: String) {
    if (logs.isEmpty()) {
        Box(Modifier.padding(16.dp)) {
            EmptyStatePanel(title = emptyTitle, message = emptyMsg, icon = Icons.Outlined.History)
        }
    } else {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(logs, key = { it.id }) { log -> ActivityLogRow(log) }
        }
    }
}

@Composable
private fun ActivityLogRow(log: ActivityLogEntity) {
    val ext = LocalBlackHoleColors.current
    val badgeColor = when (log.status) {
        "COMPLETED" -> ext.success
        "FAILED" -> ext.error
        else -> MaterialTheme.colorScheme.primary
    }
    GlassSurface(contentPadding = PaddingValues(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(log.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${log.operation} • ${log.destination} • ${FileCategoryUtils.formatTimestamp(log.timestamp)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusBadge(log.status, badgeColor)
        }
        if (log.details.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
