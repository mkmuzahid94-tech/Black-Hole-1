package com.example.ui.screens.viewers

import android.content.ComponentName
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.CloudFileEntity
import com.example.media.BlackHolePlaybackService
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GlassSurface
import com.example.ui.components.TopBarHeader
import com.example.util.FileCategoryUtils
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun MusicPlayerScreen(
    initialFileId: Long,
    audioFiles: List<CloudFileEntity>,
    onBack: () -> Unit,
    onDownloadFile: (CloudFileEntity) -> Unit
) {
    val context = LocalContext.current
    val playableTracks = remember(audioFiles) {
        audioFiles.filter { !it.localCachePath.isNullOrBlank() && File(it.localCachePath).exists() }
    }
    val selectedTrack = audioFiles.firstOrNull { it.id == initialFileId } ?: audioFiles.firstOrNull()

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var currentIndex by remember { mutableStateOf(0) }
    var repeatMode by remember { mutableStateOf(Player.REPEAT_MODE_OFF) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableStateOf(1.0f) }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, BlackHolePlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching { controller = future.get() }
            },
            MoreExecutors.directExecutor()
        )
        onDispose {
            MediaController.releaseFuture(future)
        }
    }

    LaunchedEffect(controller, playableTracks, initialFileId) {
        val player = controller ?: return@LaunchedEffect
        if (playableTracks.isNotEmpty()) {
            val mediaItems = playableTracks.map { track ->
                MediaItem.Builder()
                    .setUri(Uri.fromFile(File(track.localCachePath!!)))
                    .setMediaId(track.id.toString())
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.name)
                            .setArtist("My Black Hole Library")
                            .build()
                    )
                    .build()
            }
            val startIdx = playableTracks.indexOfFirst { it.id == initialFileId }.coerceAtLeast(0)
            player.setMediaItems(mediaItems, startIdx, 0L)
            player.prepare()
            player.play()
        }
    }

    LaunchedEffect(controller) {
        val player = controller ?: return@LaunchedEffect
        while (true) {
            isPlaying = player.isPlaying
            currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
            delay(400L)
        }
    }

    val activeTrack = playableTracks.getOrNull(currentIndex) ?: selectedTrack

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Music Player",
                subtitle = "Media3 Background Playback",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (activeTrack == null) {
                EmptyStatePanel(
                    title = "No Audio Tracks",
                    message = "Upload MP3, M4A, FLAC, or WAV files to enjoy background playback with notification controls.",
                    icon = Icons.Outlined.LibraryMusic
                )
                return@Column
            }

            if (playableTracks.none { it.id == activeTrack.id }) {
                EmptyStatePanel(
                    title = "Download Audio for Playback",
                    message = "Download \"${activeTrack.name}\" (${FileCategoryUtils.formatBytes(activeTrack.sizeBytes)}) from Telegram Cloud to stream via Media3.",
                    icon = Icons.Outlined.MusicNote,
                    actionLabel = "Download Track",
                    onAction = { onDownloadFile(activeTrack) }
                )
            } else {
                GlassSurface(highlightBorder = true) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(132.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.GraphicEq,
                                contentDescription = "Album Art",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = activeTrack.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeTrack.mimeType} • ${FileCategoryUtils.formatBytes(activeTrack.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(14.dp))
                        Slider(
                            value = if (durationMs > 0L) currentPositionMs.toFloat() / durationMs.toFloat() else 0f,
                            onValueChange = { ratio ->
                                val target = (ratio * durationMs).toLong()
                                controller?.seekTo(target)
                                currentPositionMs = target
                            }
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(FileCategoryUtils.formatDuration(currentPositionMs), style = MaterialTheme.typography.labelSmall)
                            Text(FileCategoryUtils.formatDuration(durationMs), style = MaterialTheme.typography.labelSmall)
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                shuffleEnabled = !shuffleEnabled
                                controller?.shuffleModeEnabled = shuffleEnabled
                            }) {
                                Icon(
                                    Icons.Outlined.Shuffle,
                                    "Shuffle",
                                    tint = if (shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { controller?.seekToPreviousMediaItem() }) {
                                Icon(Icons.Outlined.SkipPrevious, "Previous", modifier = Modifier.size(32.dp))
                            }
                            IconButton(
                                onClick = {
                                    controller?.let { if (it.isPlaying) it.pause() else it.play() }
                                },
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    "Play or pause",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            IconButton(onClick = { controller?.seekToNextMediaItem() }) {
                                Icon(Icons.Outlined.SkipNext, "Next", modifier = Modifier.size(32.dp))
                            }
                            IconButton(onClick = {
                                repeatMode = when (repeatMode) {
                                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                    else -> Player.REPEAT_MODE_OFF
                                }
                                controller?.repeatMode = repeatMode
                            }) {
                                Icon(
                                    if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                                    "Repeat",
                                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                FilterChip(
                                    selected = playbackSpeed == spd,
                                    onClick = {
                                        playbackSpeed = spd
                                        controller?.setPlaybackSpeed(spd)
                                    },
                                    label = { Text("${spd}x") }
                                )
                            }
                        }
                    }
                }

                Text("Playlist (${playableTracks.size})", style = MaterialTheme.typography.titleMedium)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(playableTracks, key = { _, t -> t.id }) { idx, track ->
                        GlassSurface(
                            highlightBorder = idx == currentIndex,
                            onClick = { controller?.seekTo(idx, 0L); controller?.play() },
                            contentPadding = PaddingValues(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(
                                    if (idx == currentIndex && isPlaying) Icons.Outlined.Equalizer else Icons.Outlined.MusicNote,
                                    null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(track.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(FileCategoryUtils.formatBytes(track.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
