package com.example.ui.screens.telegram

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TelegramChannelEntity
import com.example.data.local.TelegramMessageEntity
import com.example.data.local.UserAccountEntity
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.util.FileCategoryUtils

@Composable
fun TelegramExplorerScreen(
    account: UserAccountEntity?,
    channels: List<TelegramChannelEntity>,
    isSyncing: Boolean,
    selectedChannelId: Long?,
    selectedChannelMessages: List<TelegramMessageEntity>,
    onConnectTelegram: () -> Unit,
    onSetupStorageChannel: () -> Unit,
    onSyncDialogs: () -> Unit,
    onSyncIndex: () -> Unit,
    onRestoreIndex: () -> Unit,
    onInspectChannel: (Long) -> Unit,
    onVerifyChannel: (Long) -> Unit,
    onDismissChannelMessages: () -> Unit,
    onBack: () -> Unit
) {
    val ext = LocalBlackHoleColors.current
    var filterTab by remember { mutableStateOf(0) }
    var search by remember { mutableStateOf("") }

    val tabs = listOf("My Black Hole Storage", "Saved Messages", "Channels & Groups", "Private Chats")

    val filtered = remember(channels, filterTab, search) {
        val byTab = when (filterTab) {
            0 -> channels.filter { it.isStorageChannel || it.isIndexChannel }
            1 -> channels.filter { it.dialogType == "SAVED_MESSAGES" }
            2 -> channels.filter { !it.isStorageChannel && !it.isIndexChannel && it.dialogType in listOf("CHANNEL", "GROUP") }
            else -> channels.filter { it.dialogType == "PRIVATE" }
        }
        if (search.isBlank()) byTab else byTab.filter { it.title.contains(search, ignoreCase = true) }
    }

    val selectedChannel = remember(channels, selectedChannelId) {
        channels.firstOrNull { it.channelId == selectedChannelId }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Telegram Explorer",
                subtitle = "Storage channels separated from chats",
                onBack = onBack,
                actions = {
                    if (account?.isConnected == true) {
                        IconButton(onClick = onSyncDialogs, enabled = !isSyncing) {
                            Icon(Icons.Outlined.Sync, contentDescription = "Sync Telegram dialogs")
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
            ScrollableTabRow(selectedTabIndex = filterTab, edgePadding = 16.dp, containerColor = MaterialTheme.colorScheme.background) {
                tabs.forEachIndexed { idx, label ->
                    Tab(selected = filterTab == idx, onClick = { filterTab = idx }, text = { Text(label) })
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search accessible dialogs...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (account?.isConnected == true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSyncIndex,
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Index", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onRestoreIndex,
                            enabled = !isSyncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore Index", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (isSyncing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (account?.isConnected != true) {
                    EmptyStatePanel(
                        title = "Telegram Account Not Connected",
                        message = "Connect your Telegram account via MTProto to browse your private storage channels, Saved Messages, and accessible dialogs.",
                        icon = Icons.Outlined.Forum,
                        actionLabel = "Connect Telegram",
                        onAction = onConnectTelegram
                    )
                } else if (filtered.isEmpty()) {
                    EmptyStatePanel(
                        title = "No Channels in This View",
                        message = if (filterTab == 0) {
                            "Provision a dedicated private My Black Hole storage channel to isolate your cloud files from ordinary Telegram chats."
                        } else {
                            "Tap the Sync button above to fetch accessible Telegram dialogs permitted by your account."
                        },
                        icon = Icons.Outlined.Campaign,
                        actionLabel = if (filterTab == 0) "Provision Storage Channel" else "Sync Dialogs",
                        onAction = if (filterTab == 0) onSetupStorageChannel else onSyncDialogs
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.channelId }) { ch ->
                            GlassSurface(
                                onClick = { onInspectChannel(ch.channelId) },
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Icon(
                                        when {
                                            ch.isStorageChannel -> Icons.Outlined.CloudCircle
                                            ch.isIndexChannel -> Icons.Outlined.Dns
                                            ch.dialogType == "SAVED_MESSAGES" -> Icons.Outlined.BookmarkBorder
                                            else -> Icons.Outlined.Forum
                                        },
                                        null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(ch.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "ID: ${ch.channelId} • DC ${ch.dcId} • ${if (ch.isPrivate) "Private" else "Public"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (ch.dialogType == "CHANNEL" && ch.accessHash != 0L) {
                                        IconButton(onClick = { onVerifyChannel(ch.channelId) }, enabled = !isSyncing) {
                                            Icon(Icons.Outlined.VerifiedUser, contentDescription = "Verify channel access")
                                        }
                                    }
                                    StatusBadge(
                                        text = when {
                                            ch.isStorageChannel -> "Storage"
                                            ch.isIndexChannel -> "Index"
                                            else -> ch.dialogType
                                        },
                                        color = if (ch.isStorageChannel) ext.success else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedChannelId != null) {
        AlertDialog(
            onDismissRequest = onDismissChannelMessages,
            title = { Text(selectedChannel?.title ?: "Channel Messages") },
            text = {
                if (selectedChannelMessages.isEmpty()) {
                    Text(
                        if (isSyncing) "Fetching channel history via MTProto..." else "No synced messages cached for this dialog.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(selectedChannelMessages, key = { it.id }) { msg ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "#${msg.messageId} • ${msg.mediaFileName ?: msg.senderName}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                if (msg.textPreview.isNotBlank()) {
                                    Text(
                                        text = msg.textPreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (msg.hasMedia) {
                                    Text(
                                        text = "${msg.mediaMimeType ?: "file"} • ${FileCategoryUtils.formatBytes(msg.mediaSizeBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissChannelMessages) { Text("Close") }
            }
        )
    }
}
