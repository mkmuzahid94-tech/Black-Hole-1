package com.example.ui.screens.viewers

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.local.CloudFileEntity
import com.example.ui.components.*
import com.example.util.FileCategoryUtils
import java.io.File

@Composable
fun PhotoViewerScreen(
    file: CloudFileEntity?,
    onBack: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onDownload: (CloudFileEntity) -> Unit,
    onShare: (CloudFileEntity) -> Unit
) {
    var scale by remember { mutableStateOf(1f) }
    var offsetX by remember { mutableStateOf(0f) }
    var offsetY by remember { mutableStateOf(0f) }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = file?.name ?: "Photo",
                onBack = onBack,
                actions = {
                    if (file != null) {
                        IconButton(onClick = { onToggleFavorite(file.id) }) {
                            Icon(if (file.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline, "Favorite")
                        }
                        IconButton(onClick = { onDownload(file) }) {
                            Icon(Icons.Outlined.Download, "Download")
                        }
                        IconButton(onClick = { onShare(file) }) {
                            Icon(Icons.Outlined.Share, "Share")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        if (scale > 1f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val localFile = file?.localCachePath?.let { File(it) } ?: file?.thumbnailPath?.let { File(it) }
            if (file == null) {
                EmptyStatePanel(title = "Photo Not Found", message = "This file is no longer in your index.")
            } else if (localFile != null && localFile.exists()) {
                AsyncImage(
                    model = localFile,
                    contentDescription = file.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY
                        )
                )
            } else {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    EmptyStatePanel(
                        title = "Remote Cloud Photo",
                        message = "Download the full resolution image from Telegram Cloud to view it offline.",
                        icon = Icons.Outlined.CloudDownload,
                        actionLabel = "Download Full Image",
                        onAction = { onDownload(file) }
                    )
                }
            }
        }
    }
}

@Composable
fun VideoPlayerScreen(
    file: CloudFileEntity?,
    onBack: () -> Unit,
    onDownload: (CloudFileEntity) -> Unit
) {
    val context = LocalContext.current
    val localPath = file?.localCachePath?.takeIf { File(it).exists() }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = file?.name ?: "Video Player",
                onBack = onBack,
                actions = {
                    if (file != null) {
                        IconButton(onClick = { onDownload(file) }) {
                            Icon(Icons.Outlined.Download, "Download video")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            if (file == null) {
                EmptyStatePanel(title = "Video Not Found", message = "Unable to locate this video record.")
            } else if (localPath == null) {
                Box(Modifier.padding(24.dp)) {
                    EmptyStatePanel(
                        title = "Download Required for Playback",
                        message = "Stream or download \"${file.name}\" (${FileCategoryUtils.formatBytes(file.sizeBytes)}) from Telegram MTProto to play in Media3 ExoPlayer.",
                        icon = Icons.Outlined.Movie,
                        actionLabel = "Download & Cache",
                        onAction = { onDownload(file) }
                    )
                }
            } else {
                val exoPlayer = remember(localPath) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(Uri.fromFile(File(localPath))))
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(exoPlayer) {
                    onDispose { exoPlayer.release() }
                }
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun FilePreviewScreen(
    file: CloudFileEntity?,
    onBack: () -> Unit,
    onOpenPdfReader: (Long) -> Unit,
    onOpenMusicPlayer: (Long) -> Unit,
    onOpenPhotoViewer: (Long) -> Unit,
    onOpenVideoPlayer: (Long) -> Unit,
    onDownload: (CloudFileEntity) -> Unit,
    onShare: (CloudFileEntity) -> Unit,
    onToggleFavorite: (Long) -> Unit
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopBarHeader(
                title = file?.name ?: "File Details",
                onBack = onBack,
                actions = {
                    if (file != null) {
                        IconButton(onClick = { onToggleFavorite(file.id) }) {
                            Icon(if (file.isFavorite) Icons.Outlined.Star else Icons.Outlined.StarOutline, "Favorite")
                        }
                        IconButton(onClick = { onShare(file) }) {
                            Icon(Icons.Outlined.Share, "Share")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (file == null) {
            Box(Modifier.padding(padding).padding(16.dp)) {
                EmptyStatePanel(title = "File Not Found", message = "This file was removed from the index.")
            }
            return@Scaffold
        }

        val localFile = file.localCachePath?.let { File(it) }?.takeIf { it.exists() }
        val isText = file.mimeType.startsWith("text/") ||
            file.name.substringAfterLast('.', "").lowercase() in setOf("txt", "md", "json", "csv", "xml", "log")
        val isPdf = file.mimeType == "application/pdf" || file.name.endsWith(".pdf", ignoreCase = true)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassSurface(highlightBorder = true) {
                Text(file.name, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text("Category: ${file.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("MIME Type: ${file.mimeType}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Size: ${FileCategoryUtils.formatBytes(file.sizeBytes)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Telegram Channel: ${file.telegramChannelId} • Msg #${file.telegramMessageId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (file.sha256Checksum.isNotBlank()) {
                    Text("SHA-256: ${file.sha256Checksum.take(24)}...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (file.category == "IMAGES") {
                BlackHolePrimaryButton("Open Photo Viewer", onClick = { onOpenPhotoViewer(file.id) }, icon = Icons.Outlined.Image, modifier = Modifier.fillMaxWidth())
            } else if (file.category == "VIDEOS") {
                BlackHolePrimaryButton("Open Video Player", onClick = { onOpenVideoPlayer(file.id) }, icon = Icons.Outlined.PlayCircle, modifier = Modifier.fillMaxWidth())
            } else if (file.category == "AUDIO") {
                BlackHolePrimaryButton("Open Music Player", onClick = { onOpenMusicPlayer(file.id) }, icon = Icons.Outlined.MusicNote, modifier = Modifier.fillMaxWidth())
            } else if (isPdf) {
                BlackHolePrimaryButton("Open Built-in PDF Reader", onClick = { onOpenPdfReader(file.id) }, icon = Icons.Outlined.PictureAsPdf, modifier = Modifier.fillMaxWidth())
            }

            if (localFile == null) {
                BlackHoleSecondaryButton(
                    text = "Download from Telegram Cloud",
                    onClick = { onDownload(file) },
                    icon = Icons.Outlined.CloudDownload,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                if (isText) {
                    val previewText = remember(localFile) {
                        runCatching { localFile.readText().take(8000) }.getOrElse { "Unable to decode text." }
                    }
                    GlassSurface {
                        Text("Text Preview", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(previewText, style = MaterialTheme.typography.labelMedium)
                    }
                } else if (!isPdf && file.category !in listOf("IMAGES", "VIDEOS", "AUDIO")) {
                    GlassSurface {
                        Text(
                            "Native preview is not available for ${file.mimeType}. Open this downloaded file with a compatible Android application.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                BlackHoleSecondaryButton(
                    text = "Open With External App",
                    onClick = {
                        runCatching {
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, file.mimeType)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Open ${file.name}"))
                        }
                    },
                    icon = Icons.Outlined.OpenInNew,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
