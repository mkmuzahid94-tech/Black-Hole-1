package com.example.ui.screens.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudFolderEntity
import com.example.data.local.FileMetadataEntity
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils
import java.io.File

@Composable
fun GalleryScreen(
    mediaFiles: List<CloudFileEntity>,
    folders: List<CloudFolderEntity>,
    metadataList: List<FileMetadataEntity>,
    faceGroupingEnabled: Boolean,
    onToggleFaceGrouping: (Boolean) -> Unit,
    onScanFaces: () -> Unit,
    onOpenPhoto: (Long) -> Unit,
    onOpenVideo: (Long) -> Unit,
    onOpenFolder: (Long) -> Unit,
    onOpenUploadPhotos: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDownloadFile: (CloudFileEntity) -> Unit,
    onShareFile: (CloudFileEntity) -> Unit,
    onMoveFiles: (List<Long>, Long) -> Unit,
    onDeleteFiles: (List<Long>, Boolean) -> Unit
) {
    val tabs = listOf("All", "Photos", "Videos", "Albums", "People")
    var selectedTab by remember { mutableStateOf(0) }
    var timelineMode by remember { mutableStateOf(true) }
    var sortNewest by remember { mutableStateOf(true) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val filteredMedia = remember(mediaFiles, selectedTab, sortNewest) {
        val base = when (selectedTab) {
            1 -> mediaFiles.filter { it.category == "IMAGES" }
            2 -> mediaFiles.filter { it.category == "VIDEOS" }
            else -> mediaFiles
        }
        if (sortNewest) base.sortedByDescending { it.createdAt } else base.sortedBy { it.createdAt }
    }

    val groupedByMonth = remember(filteredMedia) {
        filteredMedia.groupBy { FileCategoryUtils.formatMonthYear(it.createdAt) }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Gallery",
                subtitle = "${mediaFiles.size} media items",
                actions = {
                    if (selectedTab <= 2) {
                        IconButton(onClick = { timelineMode = !timelineMode }) {
                            Icon(
                                if (timelineMode) Icons.Outlined.CalendarViewMonth else Icons.Outlined.GridView,
                                contentDescription = "Toggle timeline grouping"
                            )
                        }
                        IconButton(onClick = { sortNewest = !sortNewest }) {
                            Icon(Icons.Outlined.SwapVert, contentDescription = "Sort order")
                        }
                    }
                    IconButton(onClick = onOpenUploadPhotos, modifier = Modifier.testTag("gallery_upload_btn")) {
                        Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = "Upload media")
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
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label) }
                    )
                }
            }

            if (selectedIds.isNotEmpty() && selectedTab <= 2) {
                GlassSurface(
                    highlightBorder = true,
                    contentPadding = PaddingValues(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${selectedIds.size} selected", style = MaterialTheme.typography.labelLarge)
                        Row {
                            IconButton(onClick = {
                                selectedIds.forEach { onToggleFavorite(it) }
                                selectedIds = emptySet()
                            }) { Icon(Icons.Outlined.StarOutline, "Favorite") }
                            IconButton(onClick = { showMoveDialog = true }) { Icon(Icons.Outlined.DriveFileMove, "Move") }
                            IconButton(onClick = {
                                selectedIds.firstOrNull()?.let { id ->
                                    mediaFiles.firstOrNull { it.id == id }?.let(onDownloadFile)
                                }
                                selectedIds = emptySet()
                            }) { Icon(Icons.Outlined.Download, "Download") }
                            IconButton(onClick = {
                                selectedIds.firstOrNull()?.let { id ->
                                    mediaFiles.firstOrNull { it.id == id }?.let(onShareFile)
                                }
                                selectedIds = emptySet()
                            }) { Icon(Icons.Outlined.Share, "Share") }
                            IconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(Icons.Outlined.Delete, "Delete", tint = LocalBlackHoleColors.current.error)
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0, 1, 2 -> {
                    if (filteredMedia.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStatePanel(
                                title = "No Media Indexed",
                                message = "Upload photos or videos via the Android Photo Picker to populate your timeline.",
                                icon = Icons.Outlined.PhotoLibrary,
                                actionLabel = "Upload Photos",
                                onAction = onOpenUploadPhotos
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (timelineMode) {
                                groupedByMonth.forEach { (monthLabel, itemsInMonth) ->
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        Text(
                                            text = monthLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                                        )
                                    }
                                    items(itemsInMonth, key = { it.id }) { media ->
                                        GalleryThumbTile(
                                            file = media,
                                            isSelected = media.id in selectedIds,
                                            onClick = {
                                                if (selectedIds.isNotEmpty()) {
                                                    selectedIds = if (media.id in selectedIds) selectedIds - media.id else selectedIds + media.id
                                                } else if (media.category == "VIDEOS") {
                                                    onOpenVideo(media.id)
                                                } else {
                                                    onOpenPhoto(media.id)
                                                }
                                            },
                                            onToggleSelect = {
                                                selectedIds = if (media.id in selectedIds) selectedIds - media.id else selectedIds + media.id
                                            }
                                        )
                                    }
                                }
                            } else {
                                items(filteredMedia, key = { it.id }) { media ->
                                    GalleryThumbTile(
                                        file = media,
                                        isSelected = media.id in selectedIds,
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) {
                                                selectedIds = if (media.id in selectedIds) selectedIds - media.id else selectedIds + media.id
                                            } else if (media.category == "VIDEOS") {
                                                onOpenVideo(media.id)
                                            } else {
                                                onOpenPhoto(media.id)
                                            }
                                        },
                                        onToggleSelect = {
                                            selectedIds = if (media.id in selectedIds) selectedIds - media.id else selectedIds + media.id
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                3 -> AlbumsTabContent(folders = folders, mediaFiles = mediaFiles, onOpenFolder = onOpenFolder)
                4 -> PeopleTabContent(
                    enabled = faceGroupingEnabled,
                    onToggle = onToggleFaceGrouping,
                    onScan = onScanFaces,
                    metadataList = metadataList,
                    mediaFiles = mediaFiles,
                    onOpenPhoto = onOpenPhoto
                )
            }
        }
    }

    if (showMoveDialog) {
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text("Move Media to Folder") },
            text = {
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(folders) { folder ->
                        ListItem(
                            headlineContent = { Text(folder.name) },
                            leadingContent = { Icon(Icons.Outlined.Folder, null, tint = Color(folder.colorHex)) },
                            modifier = Modifier.clickable {
                                onMoveFiles(selectedIds.toList(), folder.id)
                                selectedIds = emptySet()
                                showMoveDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMoveDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${selectedIds.size} media item(s)?") },
            text = { Text("Confirm deletion from your indexed library.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFiles(selectedIds.toList(), true)
                    selectedIds = emptySet()
                    showDeleteConfirm = false
                }) { Text("Delete", color = LocalBlackHoleColors.current.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AlbumsScreen(
    folders: List<CloudFolderEntity>,
    mediaFiles: List<CloudFileEntity>,
    onOpenFolder: (Long) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(topBar = { TopBarHeader(title = "Albums", onBack = onBack) }) { padding ->
        Box(Modifier.padding(padding)) {
            AlbumsTabContent(folders = folders, mediaFiles = mediaFiles, onOpenFolder = onOpenFolder)
        }
    }
}

@Composable
fun PeopleFaceGroupingScreen(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onScan: () -> Unit,
    metadataList: List<FileMetadataEntity>,
    mediaFiles: List<CloudFileEntity>,
    onOpenPhoto: (Long) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(topBar = { TopBarHeader(title = "People (On-Device)", onBack = onBack) }) { padding ->
        Box(Modifier.padding(padding)) {
            PeopleTabContent(enabled, onToggle, onScan, metadataList, mediaFiles, onOpenPhoto)
        }
    }
}

@Composable
private fun AlbumsTabContent(
    folders: List<CloudFolderEntity>,
    mediaFiles: List<CloudFileEntity>,
    onOpenFolder: (Long) -> Unit
) {
    if (folders.isEmpty()) {
        Box(Modifier.padding(16.dp)) {
            EmptyStatePanel(title = "No Albums", message = "Albums mirror your cloud folders containing media.")
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(folders, key = { it.id }) { folder ->
            val count = mediaFiles.count { it.folderId == folder.id }
            GlassSurface(onClick = { onOpenFolder(folder.id) }, contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(folder.colorHex).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.PhotoAlbum, null, tint = Color(folder.colorHex))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                        Text("$count media item(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Outlined.ChevronRight, null)
                }
            }
        }
    }
}

@Composable
private fun PeopleTabContent(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onScan: () -> Unit,
    metadataList: List<FileMetadataEntity>,
    mediaFiles: List<CloudFileEntity>,
    onOpenPhoto: (Long) -> Unit
) {
    val clusters = remember(metadataList) {
        metadataList.filter { !it.faceClusterId.isNullOrBlank() }
            .groupBy { it.faceClusterId!! }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassSurface(highlightBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("On-Device Face Grouping", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Strictly local processing via Android FaceDetector. No face data or embeddings are ever uploaded or used to identify real individuals.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = onToggle)
                }
                if (enabled) {
                    Spacer(Modifier.height(10.dp))
                    BlackHoleSecondaryButton(
                        text = "Scan Cached Photos Locally",
                        onClick = onScan,
                        icon = Icons.Outlined.FaceRetouchingNatural,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (!enabled) {
            item {
                EmptyStatePanel(
                    title = "On-Device Grouping Disabled",
                    message = "Enable the toggle above to organize locally cached photos into anonymous visual clusters.",
                    icon = Icons.Outlined.Face
                )
            }
        } else if (clusters.isEmpty()) {
            item {
                EmptyStatePanel(
                    title = "No Face Clusters Yet",
                    message = "Download or cache photos locally and run an on-device scan to group visual clusters.",
                    icon = Icons.Outlined.Face
                )
            }
        } else {
            items(clusters.entries.toList(), key = { it.key }) { (clusterId, itemsInCluster) ->
                GlassSurface(onClick = {
                    itemsInCluster.firstOrNull()?.fileId?.let { id ->
                        if (mediaFiles.any { it.id == id }) onOpenPhoto(id)
                    }
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Group, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text(clusterId, style = MaterialTheme.typography.titleMedium)
                            Text("${itemsInCluster.size} locally grouped photo(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryThumbTile(
    file: CloudFileEntity,
    isSelected: Boolean,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val thumbModel = file.localCachePath?.let { File(it) } ?: file.thumbnailPath?.let { File(it) }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = if (isSelected) 2.5.dp else 0.5.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else LocalBlackHoleColors.current.subtleBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
    ) {
        if (thumbModel != null && thumbModel.exists()) {
            AsyncImage(
                model = thumbModel,
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (file.category == "VIDEOS") Icons.Outlined.PlayCircleOutline else Icons.Outlined.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (file.category == "VIDEOS") {
            Icon(
                imageVector = Icons.Outlined.PlayCircleFilled,
                contentDescription = "Video",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(20.dp)
            )
        }

        IconButton(
            onClick = onToggleSelect,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(28.dp)
                .padding(4.dp)
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = "Select media",
                tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .size(18.dp)
            )
        }
    }
}
