package com.example.ui.screens.viewers

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.data.local.CloudFileEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.TopBarHeader
import java.io.File

@Composable
fun PdfReaderScreen(
    file: CloudFileEntity?,
    onBack: () -> Unit,
    onDownload: (CloudFileEntity) -> Unit
) {
    val localFile = file?.localCachePath?.let { File(it) }?.takeIf { it.exists() }
    var pageIndex by remember { mutableStateOf(0) }
    var pageCount by remember { mutableStateOf(0) }
    var renderedPage by remember { mutableStateOf<Bitmap?>(null) }
    var renderError by remember { mutableStateOf<String?>(null) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(pageIndex, localFile) {
        scale = 1f
        offset = Offset.Zero
    }

    DisposableEffect(localFile, pageIndex) {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        if (localFile != null) {
            try {
                pfd = ParcelFileDescriptor.open(localFile, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                pageCount = renderer.pageCount
                val safeIndex = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                if (renderer.pageCount > 0) {
                    val page = renderer.openPage(safeIndex)
                    val bmp = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    renderedPage = bmp
                    renderError = null
                }
            } catch (t: Throwable) {
                renderError = t.message ?: "Unable to render PDF"
            }
        }
        onDispose {
            try { renderer?.close() } catch (_: Throwable) {}
            try { pfd?.close() } catch (_: Throwable) {}
        }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = file?.name ?: "PDF Reader",
                subtitle = if (pageCount > 0) "Page ${pageIndex + 1} of $pageCount • ${(scale * 100).toInt()}%" else null,
                onBack = onBack,
                actions = {
                    if (localFile != null && renderError == null) {
                        IconButton(
                            onClick = {
                                val nextScale = (scale - 0.5f).coerceIn(1f, 4f)
                                scale = nextScale
                                if (nextScale <= 1f) offset = Offset.Zero
                            },
                            enabled = scale > 1f
                        ) {
                            Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out")
                        }
                        TextButton(onClick = {
                            scale = 1f
                            offset = Offset.Zero
                        }) {
                            Text("${(scale * 100).toInt()}%")
                        }
                        IconButton(
                            onClick = { scale = (scale + 0.5f).coerceIn(1f, 4f) },
                            enabled = scale < 4f
                        ) {
                            Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in")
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
                .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (file == null) {
                Box(Modifier.padding(16.dp)) {
                    EmptyStatePanel(title = "PDF Missing", message = "Unable to find this document.")
                }
            } else if (localFile == null) {
                Box(Modifier.padding(24.dp)) {
                    EmptyStatePanel(
                        title = "Download PDF to View",
                        message = "Download \"${file.name}\" to read it with the built-in Android PdfRenderer.",
                        icon = Icons.Outlined.PictureAsPdf,
                        actionLabel = "Download PDF",
                        onAction = { onDownload(file) }
                    )
                }
            } else if (renderError != null) {
                Box(Modifier.padding(24.dp)) {
                    EmptyStatePanel(title = "PDF Render Error", message = renderError!!, icon = Icons.Outlined.ErrorOutline)
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp)
                        .clipToBounds()
                        .pointerInput(pageIndex) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1f) offset + pan else Offset.Zero
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    renderedPage?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF page ${pageIndex + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                                .background(Color.White)
                        )
                    } ?: CircularProgressIndicator()
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { if (pageIndex > 0) pageIndex-- },
                        enabled = pageIndex > 0
                    ) {
                        Icon(Icons.Outlined.ChevronLeft, null)
                        Text("Previous")
                    }
                    Text("${pageIndex + 1} / ${pageCount.coerceAtLeast(1)}", style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                        enabled = pageIndex < pageCount - 1
                    ) {
                        Text("Next")
                        Icon(Icons.Outlined.ChevronRight, null)
                    }
                }
            }
        }
    }
}
