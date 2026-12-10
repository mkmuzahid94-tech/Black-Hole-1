package com.example.ui.screens.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ActivityLogEntity
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudFolderEntity
import com.example.data.local.UserAccountEntity
import com.example.data.preferences.UserPreferencesState
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.ui.theme.LocalStrings
import com.example.util.FileCategoryUtils
import java.util.Calendar

@Composable
fun HomeDashboardScreen(
    account: UserAccountEntity?,
    preferences: UserPreferencesState,
    totalFiles: Int,
    totalIndexedBytes: Long,
    localCacheBytes: Long,
    pendingUploads: Int,
    isOnline: Boolean,
    folders: List<CloudFolderEntity>,
    recentFiles: List<CloudFileEntity>,
    activityLogs: List<ActivityLogEntity>,
    onOpenSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenTelegramExplorer: () -> Unit,
    onOpenShareManagement: () -> Unit,
    onOpenPcSync: () -> Unit,
    onOpenUploadCenter: () -> Unit,
    onOpenUploadPhotos: () -> Unit,
    onCreateFolder: () -> Unit,
    onImportDocs: () -> Unit,
    onOpenBackupSettings: () -> Unit,
    onOpenAllFolders: () -> Unit,
    onOpenFolder: (Long) -> Unit,
    onOpenFile: (CloudFileEntity) -> Unit,
    onConnectTelegram: () -> Unit
) {
    val strings = LocalStrings.current
    val ext = LocalBlackHoleColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night orbit"
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top Brand & Utility Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_brand_logo),
                    contentDescription = "My Black Hole",
                    modifier = Modifier.size(36.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_search_btn")
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = "Global search")
                }

                IconButton(
                    onClick = onOpenAccount,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_profile_btn")
                ) {
                    Icon(Icons.Outlined.AccountCircle, contentDescription = "Account")
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_menu_btn")
                    ) {
                        Icon(Icons.Outlined.Menu, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.favorites) },
                            leadingIcon = { Icon(Icons.Outlined.StarOutline, null) },
                            onClick = { menuExpanded = false; onOpenFavorites() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.privateVault) },
                            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                            onClick = { menuExpanded = false; onOpenVault() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.telegramExplorer) },
                            leadingIcon = { Icon(Icons.Outlined.Forum, null) },
                            onClick = { menuExpanded = false; onOpenTelegramExplorer() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.shareManagement) },
                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                            onClick = { menuExpanded = false; onOpenShareManagement() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.pcSync) },
                            leadingIcon = { Icon(Icons.Outlined.Computer, null) },
                            onClick = { menuExpanded = false; onOpenPcSync() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.notifications) },
                            leadingIcon = { Icon(Icons.Outlined.Notifications, null) },
                            onClick = { menuExpanded = false; onOpenNotifications() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(strings.accountDetails) },
                            leadingIcon = { Icon(Icons.Outlined.Badge, null) },
                            onClick = { menuExpanded = false; onOpenAccount() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.settings) },
                            leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                            onClick = { menuExpanded = false; onOpenSettings() }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.about) },
                            leadingIcon = { Icon(Icons.Outlined.Info, null) },
                            onClick = { menuExpanded = false; onOpenAbout() }
                        )
                    }
                }
            }
        }

        if (!isOnline) {
            item {
                OfflineBanner(
                    title = strings.noInternetTitle,
                    subtitle = strings.noInternetDesc
                )
            }
        }

        // Storage Overview Glass Panel
        item {
            GlassSurface(highlightBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.storageOverview,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (account?.isConnected == true) {
                                "Connected: ${account.phoneNumber} (DC ${account.dcId})"
                            } else {
                                "Telegram MTProto not connected"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        text = if (account?.isConnected == true) "Connected" else "Disconnected",
                        color = if (account?.isConnected == true) ext.success else ext.warning
                    )
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCell(
                        label = "Indexed Files",
                        value = totalFiles.toString(),
                        modifier = Modifier.weight(1f)
                    )
                    StatCell(
                        label = "App-Tracked Data",
                        value = FileCategoryUtils.formatBytes(totalIndexedBytes),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatCell(
                        label = "Local Cache",
                        value = FileCategoryUtils.formatBytes(localCacheBytes),
                        modifier = Modifier.weight(1f)
                    )
                    StatCell(
                        label = "Pending / Backup",
                        value = "$pendingUploads queued • ${if (preferences.autoBackupEnabled) "On" else "Off"}",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Tracked totals reflect files indexed by My Black Hole. Per-file limits follow Telegram account policies (2 GB standard / 4 GB Premium).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (account?.isConnected != true) {
                    Spacer(Modifier.height(12.dp))
                    BlackHolePrimaryButton(
                        text = "Connect Telegram Account",
                        onClick = onConnectTelegram,
                        icon = Icons.Outlined.Link,
                        testTag = "home_connect_tg_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Quick Actions Row (Clean horizontal pill actions, not repetitive 3-col grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.quickActions,
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionPill(Icons.Outlined.UploadFile, strings.uploadFiles, "qa_upload_files", onOpenUploadCenter)
                    QuickActionPill(Icons.Outlined.AddPhotoAlternate, strings.uploadPhotos, "qa_upload_photos", onOpenUploadPhotos)
                    QuickActionPill(Icons.Outlined.CreateNewFolder, strings.createFolder, "qa_create_folder", onCreateFolder)
                    QuickActionPill(Icons.Outlined.DocumentScanner, strings.scanDocuments, "qa_scan_docs", onImportDocs)
                    QuickActionPill(Icons.Outlined.Backup, strings.backupSettings, "qa_backup", onOpenBackupSettings)
                    QuickActionPill(Icons.Outlined.Lock, strings.privateVault, "qa_vault", onOpenVault)
                }
            }
        }

        // Folders Section
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeaderRow(
                    title = strings.folders,
                    actionLabel = "View All",
                    onAction = onOpenAllFolders
                )
                if (folders.isEmpty()) {
                    EmptyStatePanel(
                        title = "No Cloud Folders",
                        message = "Create your first cloud folder to organize files across Telegram storage channels.",
                        actionLabel = strings.createFolder,
                        onAction = onCreateFolder
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(folders, key = { it.id }) { folder ->
                            FolderChipCard(
                                folder = folder,
                                onClick = { onOpenFolder(folder.id) }
                            )
                        }
                    }
                }
            }
        }

        // Storage Activity Chart
        item {
            GlassSurface {
                SectionHeaderRow(title = strings.storageActivity)
                Spacer(Modifier.height(10.dp))
                TransferActivityMiniChart(logs = activityLogs)
            }
        }

        // Recent Files
        item {
            SectionHeaderRow(
                title = strings.recentFiles,
                actionLabel = if (recentFiles.isNotEmpty()) "${recentFiles.size} items" else null,
                onAction = onOpenAllFolders
            )
        }

        if (recentFiles.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "Your Digital Universe Awaits",
                    message = "Upload files to Telegram Cloud or store sensitive items locally in your Private Vault.",
                    icon = Icons.Outlined.CloudQueue,
                    actionLabel = strings.uploadFiles,
                    onAction = onOpenUploadCenter
                )
            }
        } else {
            items(recentFiles, key = { it.id }) { file ->
                RecentFileRow(file = file, onClick = { onOpenFile(file) })
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    val ext = LocalBlackHoleColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ext.deepGraphite.copy(alpha = 0.7f))
            .padding(12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalBlackHoleColors.current.subtleBorder),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun FolderChipCard(folder: CloudFolderEntity, onClick: () -> Unit) {
    val accent = Color(folder.colorHex)
    GlassSurface(
        modifier = Modifier.width(172.dp),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Folder, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            if (folder.isPinned) {
                Icon(Icons.Outlined.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "${folder.itemCount} files • ${FileCategoryUtils.formatBytes(folder.totalSizeBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = FileCategoryUtils.formatTimestamp(folder.updatedAt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentFileRow(file: CloudFileEntity, onClick: () -> Unit) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val icon = when (file.category) {
                "IMAGES" -> Icons.Outlined.Image
                "VIDEOS" -> Icons.Outlined.PlayCircle
                "AUDIO" -> Icons.Outlined.MusicNote
                "DOCUMENTS" -> Icons.Outlined.Description
                "ARCHIVES" -> Icons.Outlined.FolderZip
                "APPLICATIONS" -> Icons.Outlined.Android
                else -> Icons.Outlined.InsertDriveFile
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${FileCategoryUtils.formatBytes(file.sizeBytes)} • ${file.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (file.isFavorite) {
                Icon(Icons.Outlined.Star, contentDescription = "Favorite", tint = LocalBlackHoleColors.current.warning, modifier = Modifier.size(18.dp))
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TransferActivityMiniChart(logs: List<ActivityLogEntity>) {
    val ext = LocalBlackHoleColors.current
    val uploadColor = MaterialTheme.colorScheme.primary
    val downloadColor = ext.success

    // Aggregate last 7 activity buckets cleanly from real logs
    val buckets = remember(logs) {
        val recent = logs.take(28)
        val uploads = IntArray(7)
        val downloads = IntArray(7)
        recent.forEachIndexed { index, log ->
            val b = index % 7
            if (log.operation == "UPLOAD" || log.operation == "BACKUP") uploads[b]++
            if (log.operation == "DOWNLOAD") downloads[b]++
        }
        uploads to downloads
    }

    val maxVal = maxOf(1, (buckets.first.maxOrNull() ?: 0), (buckets.second.maxOrNull() ?: 0))

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(uploadColor))
                Text("Uploads (${logs.count { it.operation == "UPLOAD" || it.operation == "BACKUP" }})", style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(downloadColor))
                Text("Downloads (${logs.count { it.operation == "DOWNLOAD" }})", style = MaterialTheme.typography.labelSmall)
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
        ) {
            val groupWidth = size.width / 7f
            val barWidth = (groupWidth * 0.26f).coerceAtLeast(8f)
            for (i in 0 until 7) {
                val upH = ((buckets.first[i].toFloat() / maxVal) * (size.height - 8f)).coerceAtLeast(4f)
                val downH = ((buckets.second[i].toFloat() / maxVal) * (size.height - 8f)).coerceAtLeast(4f)
                val baseX = i * groupWidth + groupWidth * 0.2f
                drawRoundRect(
                    color = uploadColor,
                    topLeft = Offset(baseX, size.height - upH),
                    size = Size(barWidth, upH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = downloadColor,
                    topLeft = Offset(baseX + barWidth + 6f, size.height - downH),
                    size = Size(barWidth, downH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }
    }
}
