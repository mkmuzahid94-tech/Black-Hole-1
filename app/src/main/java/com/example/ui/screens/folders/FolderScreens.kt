package com.example.ui.screens.folders

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudFolderEntity
import com.example.ui.components.*
import com.example.ui.theme.FolderColorSwatches
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils
import kotlinx.coroutines.launch

@Composable
fun CloudFolderExplorerScreen(
    folders: List<CloudFolderEntity>,
    onBack: () -> Unit,
    onOpenFolder: (Long) -> Unit,
    onCreateFolder: (name: String, parentId: Long?, colorHex: Long) -> Unit,
    onRenameFolder: (Long, String) -> Unit,
    onUpdateFolderColor: (Long, Long) -> Unit,
    onTogglePin: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDeleteFolder: (Long) -> Unit,
    onExportManifest: suspend () -> String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCreateDialog by remember { mutableStateOf(false) }
    var sortBy by remember { mutableStateOf("PINNED") }
    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<CloudFolderEntity?>(null) }
    var colorTarget by remember { mutableStateOf<CloudFolderEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<CloudFolderEntity?>(null) }

    val displayedFolders = remember(folders, sortBy, query) {
        val rootOnly = folders.filter { it.parentFolderId == null }
        val filtered = if (query.isBlank()) rootOnly else folders.filter { it.name.contains(query, ignoreCase = true) }
        when (sortBy) {
            "NAME" -> filtered.sortedBy { it.name.lowercase() }
            "SIZE" -> filtered.sortedByDescending { it.totalSizeBytes }
            "DATE" -> filtered.sortedByDescending { it.updatedAt }
            else -> filtered.sortedWith(compareByDescending<CloudFolderEntity> { it.isPinned }.thenByDescending { it.updatedAt })
        }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Cloud Folders",
                subtitle = "${folders.size} indexed folders",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            val manifest = onExportManifest()
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, "My Black Hole Cloud Index Manifest")
                                putExtra(Intent.EXTRA_TEXT, manifest)
                            }
                            context.startActivity(Intent.createChooser(intent, "Export Cloud Index Manifest"))
                        }
                    }) {
                        Icon(Icons.Outlined.Download, contentDescription = "Export manifest")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_create_folder")
            ) {
                Icon(Icons.Outlined.CreateNewFolder, contentDescription = "Create folder")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search folders...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("PINNED" to "Pinned", "NAME" to "Name", "SIZE" to "Size", "DATE" to "Modified").forEach { (key, label) ->
                    FilterChip(
                        selected = sortBy == key,
                        onClick = { sortBy = key },
                        label = { Text(label) }
                    )
                }
            }

            if (displayedFolders.isEmpty()) {
                EmptyStatePanel(
                    title = "No matching folders",
                    message = "Create a cloud folder to organize files across private Telegram channels.",
                    actionLabel = "Create Folder",
                    onAction = { showCreateDialog = true }
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(displayedFolders, key = { it.id }) { folder ->
                        FolderRowCard(
                            folder = folder,
                            onClick = { onOpenFolder(folder.id) },
                            onPin = { onTogglePin(folder.id) },
                            onFavorite = { onToggleFavorite(folder.id) },
                            onRename = { renameTarget = folder },
                            onColor = { colorTarget = folder },
                            onDelete = { deleteTarget = folder }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, color ->
                onCreateFolder(name, null, color)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Folder") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("Folder Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameFolder(target.id, newName)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    colorTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { colorTarget = null },
            title = { Text("Folder Color") },
            text = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FolderColorSwatches.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (target.colorHex == hex) 2.5.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdateFolderColor(target.id, hex)
                                    colorTarget = null
                                }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { colorTarget = null }) { Text("Close") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = { Text("This removes the folder and its local index entries. Files already sent to Telegram channels remain untouched unless individually deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFolder(target.id)
                    deleteTarget = null
                }) { Text("Delete", color = LocalBlackHoleColors.current.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun FolderDetailsScreen(
    folder: CloudFolderEntity?,
    childFolders: List<CloudFolderEntity>,
    files: List<CloudFileEntity>,
    allFolders: List<CloudFolderEntity>,
    onBack: () -> Unit,
    onOpenFolder: (Long) -> Unit,
    onOpenFile: (CloudFileEntity) -> Unit,
    onCreateSubfolder: (String, Long?, Long) -> Unit,
    onUploadToFolder: () -> Unit,
    onMoveFiles: (List<Long>, Long) -> Unit,
    onCopyFiles: (List<Long>, Long) -> Unit,
    onDeleteFiles: (List<Long>, Boolean) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showCreateSub by remember { mutableStateOf(false) }
    var showMovePicker by remember { mutableStateOf<Boolean?>(null) } // true=move, false=copy
    var deleteConfirmIds by remember { mutableStateOf<List<Long>?>(null) }

    val filteredFiles = remember(files, search) {
        if (search.isBlank()) files else files.filter { it.name.contains(search, ignoreCase = true) }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = folder?.name ?: "Folder",
                subtitle = if (folder != null) {
                    val chLabel = if (folder.telegramChannelId != 0L) "Channel #${folder.telegramChannelId}" else "Local Index Only"
                    "${files.size} files • $chLabel"
                } else null,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showCreateSub = true }) {
                        Icon(Icons.Outlined.CreateNewFolder, contentDescription = "New subfolder")
                    }
                    IconButton(onClick = onUploadToFolder) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = "Upload here")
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search inside folder...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (selectedIds.isNotEmpty()) {
                GlassSurface(highlightBorder = true, contentPadding = PaddingValues(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("${selectedIds.size} selected", style = MaterialTheme.typography.labelLarge)
                        Row {
                            TextButton(onClick = { showMovePicker = true }) { Text("Move") }
                            TextButton(onClick = { showMovePicker = false }) { Text("Copy") }
                            TextButton(onClick = {
                                deleteConfirmIds = selectedIds.toList()
                            }) { Text("Delete", color = LocalBlackHoleColors.current.error) }
                        }
                    }
                }
            }

            if (childFolders.isEmpty() && filteredFiles.isEmpty()) {
                EmptyStatePanel(
                    title = "Empty Folder",
                    message = "Upload files into \"${folder?.name ?: "this folder"}\" or create a nested subfolder.",
                    actionLabel = "Upload Files",
                    onAction = onUploadToFolder
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (childFolders.isNotEmpty()) {
                        items(childFolders, key = { "sub_${it.id}" }) { sub ->
                            GlassSurface(onClick = { onOpenFolder(sub.id) }, contentPadding = PaddingValues(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Icon(Icons.Outlined.Folder, null, tint = Color(sub.colorHex))
                                    Column(Modifier.weight(1f)) {
                                        Text(sub.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${sub.itemCount} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Outlined.ChevronRight, null)
                                }
                            }
                        }
                    }

                    items(filteredFiles, key = { it.id }) { file ->
                        val isSelected = file.id in selectedIds
                        GlassSurface(
                            highlightBorder = isSelected,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    selectedIds = if (isSelected) selectedIds - file.id else selectedIds + file.id
                                } else {
                                    onOpenFile(file)
                                }
                            },
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                IconButton(
                                    onClick = {
                                        selectedIds = if (isSelected) selectedIds - file.id else selectedIds + file.id
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                        contentDescription = "Select",
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${FileCategoryUtils.formatBytes(file.sizeBytes)} • ${file.category}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSub && folder != null) {
        CreateFolderDialog(
            title = "Create Subfolder",
            onDismiss = { showCreateSub = false },
            onConfirm = { name, color ->
                onCreateSubfolder(name, folder.id, color)
                showCreateSub = false
            }
        )
    }

    showMovePicker?.let { isMove ->
        AlertDialog(
            onDismissRequest = { showMovePicker = null },
            title = { Text(if (isMove) "Move to Folder" else "Copy to Folder") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                    items(allFolders.filter { it.id != folder?.id }) { dest ->
                        ListItem(
                            headlineContent = { Text(dest.name) },
                            leadingContent = { Icon(Icons.Outlined.Folder, null, tint = Color(dest.colorHex)) },
                            modifier = Modifier.clickable {
                                if (isMove) onMoveFiles(selectedIds.toList(), dest.id)
                                else onCopyFiles(selectedIds.toList(), dest.id)
                                selectedIds = emptySet()
                                showMovePicker = null
                            }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMovePicker = null }) { Text("Cancel") } }
        )
    }

    deleteConfirmIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { deleteConfirmIds = null },
            title = { Text("Delete ${ids.size} file(s)?") },
            text = { Text("Remove from My Black Hole index and local cache, or also delete the message from your Telegram channel.") },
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

@Composable
fun CreateFolderDialog(
    title: String = "Create Cloud Folder",
    onDismiss: () -> Unit,
    onConfirm: (name: String, colorHex: Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(FolderColorSwatches.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_folder_name_input")
                )
                Text("Folder Accent Color", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FolderColorSwatches.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selectedColor == hex) 2.5.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim(), selectedColor) },
                modifier = Modifier.testTag("create_folder_confirm_btn")
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun FolderRowCard(
    folder: CloudFolderEntity,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onFavorite: () -> Unit,
    onRename: () -> Unit,
    onColor: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val accent = Color(folder.colorHex)

    GlassSurface(onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Folder, contentDescription = null, tint = accent)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(folder.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (folder.isPinned) Icon(Icons.Outlined.PushPin, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    if (folder.isFavorite) Icon(Icons.Outlined.Star, null, modifier = Modifier.size(14.dp), tint = LocalBlackHoleColors.current.warning)
                }
                Text(
                    "${folder.itemCount} files • ${FileCategoryUtils.formatBytes(folder.totalSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "Folder actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(if (folder.isPinned) "Unpin" else "Pin") }, onClick = { menuOpen = false; onPin() })
                    DropdownMenuItem(text = { Text(if (folder.isFavorite) "Remove Favorite" else "Add to Favorites") }, onClick = { menuOpen = false; onFavorite() })
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; onRename() })
                    DropdownMenuItem(text = { Text("Change Color") }, onClick = { menuOpen = false; onColor() })
                    DropdownMenuItem(text = { Text("Delete", color = LocalBlackHoleColors.current.error) }, onClick = { menuOpen = false; onDelete() })
                }
            }
        }
    }
}
