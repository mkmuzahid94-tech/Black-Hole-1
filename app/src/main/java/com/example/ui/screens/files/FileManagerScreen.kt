package com.example.ui.screens.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudFolderEntity
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils

@Composable
fun FileManagerScreen(
    files: List<CloudFileEntity>,
    folders: List<CloudFolderEntity>,
    onOpenFile: (CloudFileEntity) -> Unit,
    onOpenUploadCenter: () -> Unit,
    onRenameFile: (Long, String) -> Unit,
    onMoveFiles: (List<Long>, Long) -> Unit,
    onCopyFiles: (List<Long>, Long) -> Unit,
    onDownloadFile: (CloudFileEntity) -> Unit,
    onShareFile: (CloudFileEntity) -> Unit,
    onDeleteFiles: (List<Long>, Boolean) -> Unit,
    onToggleFavorite: (Long) -> Unit
) {
    val categories = listOf(
        "ALL" to "All Files",
        "IMAGES" to "Images",
        "VIDEOS" to "Videos",
        "AUDIO" to "Audio",
        "DOCUMENTS" to "Documents",
        "ARCHIVES" to "Archives",
        "APPLICATIONS" to "Applications",
        "OTHER" to "Other Files"
    )

    var selectedCategory by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }
    var isGrid by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf("DATE") }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var detailTarget by remember { mutableStateOf<CloudFileEntity?>(null) }
    var renameTarget by remember { mutableStateOf<CloudFileEntity?>(null) }
    var moveMode by remember { mutableStateOf<Boolean?>(null) }
    var deleteConfirmIds by remember { mutableStateOf<List<Long>?>(null) }

    val displayed = remember(files, selectedCategory, search, sortBy) {
        val byCat = if (selectedCategory == "ALL") files else files.filter { it.category == selectedCategory }
        val bySearch = if (search.isBlank()) byCat else byCat.filter { it.name.contains(search, ignoreCase = true) }
        when (sortBy) {
            "NAME" -> bySearch.sortedBy { it.name.lowercase() }
            "SIZE" -> bySearch.sortedByDescending { it.sizeBytes }
            "TYPE" -> bySearch.sortedBy { it.category }
            else -> bySearch.sortedByDescending { it.createdAt }
        }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "File Manager",
                subtitle = "${displayed.size} files",
                actions = {
                    IconButton(onClick = { isGrid = !isGrid }, modifier = Modifier.testTag("fm_toggle_layout")) {
                        Icon(if (isGrid) Icons.Outlined.ViewList else Icons.Outlined.GridView, contentDescription = "Toggle layout")
                    }
                    IconButton(onClick = onOpenUploadCenter, modifier = Modifier.testTag("fm_upload_btn")) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = "Upload")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter by filename...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { (key, label) ->
                    FilterChip(
                        selected = selectedCategory == key,
                        onClick = { selectedCategory = key },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sort:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf("DATE" to "Date", "NAME" to "Name", "SIZE" to "Size", "TYPE" to "Type").forEach { (key, label) ->
                    FilterChip(
                        selected = sortBy == key,
                        onClick = { sortBy = key },
                        label = { Text(label) }
                    )
                }
            }

            if (selectedIds.isNotEmpty()) {
                GlassSurface(highlightBorder = true, contentPadding = PaddingValues(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${selectedIds.size} selected", style = MaterialTheme.typography.labelLarge)
                        Row {
                            TextButton(onClick = { moveMode = true }) { Text("Move") }
                            TextButton(onClick = { moveMode = false }) { Text("Copy") }
                            TextButton(onClick = { deleteConfirmIds = selectedIds.toList() }) {
                                Text("Delete", color = LocalBlackHoleColors.current.error)
                            }
                        }
                    }
                }
            }

            if (displayed.isEmpty()) {
                EmptyStatePanel(
                    title = "No Files Found",
                    message = "Upload documents, archives, audio, or media into your cloud library.",
                    actionLabel = "Upload Files",
                    onAction = onOpenUploadCenter
                )
            } else if (isGrid) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(displayed, key = { it.id }) { file ->
                        val selected = file.id in selectedIds
                        GlassSurface(
                            highlightBorder = selected,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    selectedIds = if (selected) selectedIds - file.id else selectedIds + file.id
                                } else onOpenFile(file)
                            },
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Icon(categoryIcon(file.category), null, tint = MaterialTheme.colorScheme.primary)
                                IconButton(
                                    onClick = { detailTarget = file },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Outlined.MoreVert, contentDescription = "File options", modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(FileCategoryUtils.formatBytes(file.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(displayed, key = { it.id }) { file ->
                        val selected = file.id in selectedIds
                        GlassSurface(
                            highlightBorder = selected,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    selectedIds = if (selected) selectedIds - file.id else selectedIds + file.id
                                } else onOpenFile(file)
                            },
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                IconButton(
                                    onClick = { selectedIds = if (selected) selectedIds - file.id else selectedIds + file.id },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        if (selected) Icons.Outlined.CheckCircle else categoryIcon(file.category),
                                        contentDescription = "Select file",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${FileCategoryUtils.formatBytes(file.sizeBytes)} • ${FileCategoryUtils.formatTimestamp(file.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onToggleFavorite(file.id) }) {
                                    Icon(
                                        if (file.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                                        contentDescription = "Favorite",
                                        tint = if (file.isFavorite) LocalBlackHoleColors.current.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { detailTarget = file }) {
                                    Icon(Icons.Outlined.MoreVert, contentDescription = "More actions")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    detailTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { detailTarget = null },
            title = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Type: ${file.mimeType}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${FileCategoryUtils.formatBytes(file.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Telegram Message ID: ${file.telegramMessageId}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    ListItem(headlineContent = { Text("Rename") }, leadingContent = { Icon(Icons.Outlined.Edit, null) }, modifier = Modifier.clickable {
                        renameTarget = file
                        detailTarget = null
                    })
                    ListItem(headlineContent = { Text("Download") }, leadingContent = { Icon(Icons.Outlined.Download, null) }, modifier = Modifier.clickable {
                        onDownloadFile(file)
                        detailTarget = null
                    })
                    ListItem(headlineContent = { Text("Share") }, leadingContent = { Icon(Icons.Outlined.Share, null) }, modifier = Modifier.clickable {
                        onShareFile(file)
                        detailTarget = null
                    })
                    ListItem(headlineContent = { Text("Delete", color = LocalBlackHoleColors.current.error) }, leadingContent = { Icon(Icons.Outlined.Delete, null, tint = LocalBlackHoleColors.current.error) }, modifier = Modifier.clickable {
                        deleteConfirmIds = listOf(file.id)
                        detailTarget = null
                    })
                }
            },
            confirmButton = { TextButton(onClick = { detailTarget = null }) { Text("Close") } }
        )
    }

    renameTarget?.let { file ->
        var newName by remember(file) { mutableStateOf(file.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename File") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    onRenameFile(file.id, newName)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    moveMode?.let { isMove ->
        AlertDialog(
            onDismissRequest = { moveMode = null },
            title = { Text(if (isMove) "Move to Folder" else "Copy to Folder") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(folders) { folder ->
                        ListItem(
                            headlineContent = { Text(folder.name) },
                            leadingContent = { Icon(Icons.Outlined.Folder, null, tint = Color(folder.colorHex)) },
                            modifier = Modifier.clickable {
                                if (isMove) onMoveFiles(selectedIds.toList(), folder.id)
                                else onCopyFiles(selectedIds.toList(), folder.id)
                                selectedIds = emptySet()
                                moveMode = null
                            }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { moveMode = null }) { Text("Cancel") } }
        )
    }

    deleteConfirmIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { deleteConfirmIds = null },
            title = { Text("Delete ${ids.size} file(s)?") },
            text = { Text("Remove from My Black Hole index and local cache. You can also delete the message from your Telegram channel.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFiles(ids, true)
                    selectedIds = emptySet()
                    deleteConfirmIds = null
                }) { Text("Delete Everywhere", color = LocalBlackHoleColors.current.error) }
            },
            dismissButton = {
                TextButton(onClick = {
                    onDeleteFiles(ids, false)
                    selectedIds = emptySet()
                    deleteConfirmIds = null
                }) { Text("Remove Index Only") }
            }
        )
    }
}

private fun categoryIcon(category: String) = when (category) {
    "IMAGES" -> Icons.Outlined.Image
    "VIDEOS" -> Icons.Outlined.Movie
    "AUDIO" -> Icons.Outlined.MusicNote
    "DOCUMENTS" -> Icons.Outlined.Description
    "ARCHIVES" -> Icons.Outlined.FolderZip
    "APPLICATIONS" -> Icons.Outlined.Android
    else -> Icons.Outlined.InsertDriveFile
}
