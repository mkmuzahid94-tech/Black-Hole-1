package com.example.ui.screens.favorites

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CloudFileEntity
import com.example.data.local.CloudFolderEntity
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils

@Composable
fun FavoritesScreen(
    favoriteFiles: List<CloudFileEntity>,
    favoriteFolders: List<CloudFolderEntity>,
    onBack: () -> Unit,
    onOpenFile: (CloudFileEntity) -> Unit,
    onOpenFolder: (Long) -> Unit,
    onToggleFavoriteFile: (Long) -> Unit,
    onToggleFavoriteFolder: (Long) -> Unit,
    onDownloadFile: (CloudFileEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf("DATE") }

    val filteredFiles = remember(favoriteFiles, query, sortBy) {
        val base = if (query.isBlank()) favoriteFiles else favoriteFiles.filter { it.name.contains(query, ignoreCase = true) }
        when (sortBy) {
            "NAME" -> base.sortedBy { it.name.lowercase() }
            "SIZE" -> base.sortedByDescending { it.sizeBytes }
            else -> base.sortedByDescending { it.lastAccessedAt }
        }
    }

    val filteredFolders = remember(favoriteFolders, query) {
        if (query.isBlank()) favoriteFolders else favoriteFolders.filter { it.name.contains(query, ignoreCase = true) }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Favorites",
                subtitle = "${favoriteFiles.size} files • ${favoriteFolders.size} folders",
                onBack = onBack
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
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search favorites...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("DATE" to "Recent", "NAME" to "Name", "SIZE" to "Size").forEach { (k, label) ->
                    FilterChip(selected = sortBy == k, onClick = { sortBy = k }, label = { Text(label) })
                }
            }

            if (filteredFiles.isEmpty() && filteredFolders.isEmpty()) {
                EmptyStatePanel(
                    title = "No Favorites Yet",
                    message = "Star important files or folders from anywhere in My Black Hole. Favorites are stored in local app metadata without altering Telegram messages.",
                    icon = Icons.Outlined.StarOutline
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (filteredFolders.isNotEmpty()) {
                        item { Text("Starred Folders", style = MaterialTheme.typography.titleMedium) }
                        items(filteredFolders, key = { "fav_folder_${it.id}" }) { folder ->
                            GlassSurface(onClick = { onOpenFolder(folder.id) }, contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Outlined.Folder, null, tint = Color(folder.colorHex))
                                    Column(Modifier.weight(1f)) {
                                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${folder.itemCount} items", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onToggleFavoriteFolder(folder.id) }) {
                                        Icon(Icons.Outlined.Star, "Unstar", tint = LocalBlackHoleColors.current.warning)
                                    }
                                }
                            }
                        }
                    }

                    if (filteredFiles.isNotEmpty()) {
                        item { Text("Starred Files", style = MaterialTheme.typography.titleMedium) }
                        items(filteredFiles, key = { "fav_file_${it.id}" }) { file ->
                            GlassSurface(onClick = { onOpenFile(file) }, contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Outlined.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f)) {
                                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${FileCategoryUtils.formatBytes(file.sizeBytes)} • ${file.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onDownloadFile(file) }) {
                                        Icon(Icons.Outlined.Download, "Download")
                                    }
                                    IconButton(onClick = { onToggleFavoriteFile(file.id) }) {
                                        Icon(Icons.Outlined.Star, "Unstar", tint = LocalBlackHoleColors.current.warning)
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
fun SearchScreen(
    allFiles: List<CloudFileEntity>,
    allFolders: List<CloudFolderEntity>,
    onBack: () -> Unit,
    onOpenFile: (CloudFileEntity) -> Unit,
    onOpenFolder: (Long) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }
    var dateFilter by remember { mutableStateOf("ANY") } // ANY, 7D, 30D
    var folderFilterId by remember { mutableStateOf<Long?>(null) }

    val now = System.currentTimeMillis()
    val matchedFolders = remember(allFolders, query, typeFilter) {
        if (typeFilter !in listOf("ALL", "FOLDERS")) emptyList()
        else if (query.isBlank()) allFolders.take(5)
        else allFolders.filter { it.name.contains(query, ignoreCase = true) }
    }

    val matchedFiles = remember(allFiles, query, typeFilter, dateFilter, folderFilterId) {
        allFiles.filter { file ->
            val matchesQuery = query.isBlank() || file.name.contains(query, ignoreCase = true)
            val matchesType = when (typeFilter) {
                "ALL" -> true
                "FAVORITES" -> file.isFavorite
                "RECENT" -> true
                "FOLDERS" -> false
                else -> file.category == typeFilter
            }
            val matchesDate = when (dateFilter) {
                "7D" -> (now - file.createdAt) <= 7L * 86_400_000L
                "30D" -> (now - file.createdAt) <= 30L * 86_400_000L
                else -> true
            }
            val matchesFolder = folderFilterId == null || file.folderId == folderFilterId
            matchesQuery && matchesType && matchesDate && matchesFolder
        }.let { list ->
            if (typeFilter == "RECENT") list.sortedByDescending { it.lastAccessedAt } else list
        }
    }

    Scaffold(
        topBar = { TopBarHeader(title = "Global Search", subtitle = "Local indexed metadata search", onBack = onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search files, folders, photos, audio...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "All",
                    "FOLDERS" to "Folders",
                    "IMAGES" to "Photos",
                    "VIDEOS" to "Videos",
                    "DOCUMENTS" to "Docs",
                    "AUDIO" to "Audio",
                    "FAVORITES" to "Favorites",
                    "RECENT" to "Recent"
                ).forEach { (k, label) ->
                    FilterChip(selected = typeFilter == k, onClick = { typeFilter = k }, label = { Text(label) })
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ANY" to "Any Time", "7D" to "Last 7 Days", "30D" to "Last 30 Days").forEach { (k, label) ->
                    FilterChip(selected = dateFilter == k, onClick = { dateFilter = k }, label = { Text(label) })
                }
                if (folderFilterId != null) {
                    FilterChip(
                        selected = true,
                        onClick = { folderFilterId = null },
                        label = { Text("Clear Folder Filter") }
                    )
                }
            }

            if (matchedFolders.isEmpty() && matchedFiles.isEmpty()) {
                EmptyStatePanel(
                    title = "No Matches Found",
                    message = "Try a different filename, category, or date range.",
                    icon = Icons.Outlined.SearchOff
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    if (matchedFolders.isNotEmpty()) {
                        item { Text("Folders", style = MaterialTheme.typography.titleMedium) }
                        items(matchedFolders, key = { "sf_${it.id}" }) { folder ->
                            GlassSurface(onClick = { onOpenFolder(folder.id) }, contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Outlined.Folder, null, tint = Color(folder.colorHex))
                                    Column(Modifier.weight(1f)) {
                                        Text(folder.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${folder.itemCount} files", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { folderFilterId = folder.id }) { Text("Filter") }
                                }
                            }
                        }
                    }

                    if (matchedFiles.isNotEmpty()) {
                        item { Text("Files (${matchedFiles.size})", style = MaterialTheme.typography.titleMedium) }
                        items(matchedFiles, key = { "sfile_${it.id}" }) { file ->
                            GlassSurface(onClick = { onOpenFile(file) }, contentPadding = PaddingValues(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Outlined.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f)) {
                                        Text(file.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${FileCategoryUtils.formatBytes(file.sizeBytes)} • ${file.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Outlined.ChevronRight, null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
