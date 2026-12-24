package dev.lunaspede.musicmedia.ui.media

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.lunaspede.musicmedia.data.MediaItem
import dev.lunaspede.musicmedia.data.MediaType
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MediaViewer(
    items: List<MediaItem>,
    startIndex: Int,
    onClose: () -> Unit,
    onDelete: (MediaItem, Int?) -> Unit
) {
    androidx.activity.compose.BackHandler { onClose() }
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var chromeVisible by remember { mutableStateOf(true) }
    val context = LocalContext.current
    var showInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val current = items.getOrNull(pagerState.currentPage)

    fun goToPage(page: Int) {
        val target = page.coerceIn(0, items.size - 1)
        scope.launch { pagerState.animateScrollToPage(target) }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            userScrollEnabled = true,
            key = { "${items[it].type}_${items[it].id}" }
        ) { page ->
            val item = items[page]
            val isCurrent = pagerState.currentPage == page
            if (item.type == MediaType.IMAGE) {
                ZoomableImage(
                    item = item,
                    onTap = { chromeVisible = !chromeVisible }
                )
            } else {
                VideoPage(
                    item = item,
                    isActive = isCurrent,
                    onTap = { chromeVisible = !chromeVisible }
                )
            }
        }

        // Previous / Next arrows for tapping through media (swipe also works)
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible && items.size > 1 && pagerState.currentPage > 0,
            modifier = Modifier.align(Alignment.CenterStart),
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            IconButton(
                onClick = { goToPage(pagerState.currentPage - 1) },
                modifier = Modifier
                    .padding(start = 6.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000))
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous media", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible && items.size > 1 && pagerState.currentPage < items.size - 1,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            IconButton(
                onClick = { goToPage(pagerState.currentPage + 1) },
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000))
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next media", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }

        // Top chrome
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Close", tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            current?.displayName ?: "",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val ts = current?.let { if (it.dateTaken > 0) it.dateTaken else it.dateAdded * 1000L } ?: 0L
                        if (ts > 0) {
                            Text(
                                SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(ts)),
                                color = Color(0xCCFFFFFF),
                                fontSize = 12.sp
                            )
                        }
                    }
                    Text("${pagerState.currentPage + 1}/${items.size}", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                }
            }
        }

        // Bottom actions
        androidx.compose.animation.AnimatedVisibility(
            visible = chromeVisible && current != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ViewerAction(icon = Icons.Rounded.Share, label = "Share") {
                        current?.let { shareItem(context, it) }
                    }
                    ViewerAction(icon = Icons.Rounded.Info, label = "Info") { showInfo = true }
                    ViewerAction(icon = Icons.Rounded.Delete, label = "Delete") { confirmDelete = true }
                }
            }
        }
    }

    // Info sheet
    if (showInfo && current != null) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Close") } },
            title = { Text("Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoRow("Name", current.displayName)
                    InfoRow("Type", current.mimeType)
                    InfoRow("Size", formatBytes(current.size))
                    if (current.width > 0 && current.height > 0) InfoRow("Resolution", "${current.width} × ${current.height}")
                    if (current.durationMs > 0) InfoRow("Duration", formatDuration(current.durationMs))
                    val ts = if (current.dateTaken > 0) current.dateTaken else current.dateAdded * 1000L
                    if (ts > 0) InfoRow("Date", SimpleDateFormat("EEEE, MMM d, yyyy h:mm a", Locale.getDefault()).format(Date(ts)))
                    InfoRow("Album", current.bucketName)
                }
            }
        )
    }

    // Delete confirm
    if (confirmDelete && current != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val next = if (items.size <= 1) null else pagerState.currentPage
                    onDelete(current, next)
                }) { Text("Delete", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            title = { Text("Delete this item?") },
            text = { Text("This will remove it from your device.") }
        )
    }
}

@Composable
private fun ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(12.dp)) {
        Icon(icon, contentDescription = label, tint = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun InfoRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text("$k: ", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(v, color = TextPrimary, fontSize = 13.sp)
    }
}

@Composable
private fun ZoomableImage(item: MediaItem, onTap: () -> Unit) {
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(item.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(item.id) { mutableFloatStateOf(0f) }
    val state = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        if (scale > 1f) {
            offsetX += panChange.x
            offsetY += panChange.y
        } else {
            offsetX = 0f; offsetY = 0f
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1f) { scale = 1f; offsetX = 0f; offsetY = 0f } else { scale = 2.5f }
                    },
                    onTap = { onTap() }
                )
            }
            .then(if (scale > 1f) Modifier.transformable(state) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(item.uri).crossfade(true).build(),
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        )
    }
}

@Composable
private fun VideoPage(item: MediaItem, isActive: Boolean, onTap: () -> Unit) {
    val context = LocalContext.current
    val exoPlayer = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(isActive) {
        if (isActive) {
            exoPlayer.playWhenReady = true
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
        onDispose { }
    }
    DisposableEffect(item.uri) {
        onDispose { exoPlayer.release() }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
                setShowNextButton(false)
                setShowPreviousButton(false)
                setBackgroundColor(android.graphics.Color.BLACK)
                setOnClickListener { onTap() }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun shareItem(context: android.content.Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = item.mimeType
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share"))
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return "%.1f %s".format(v, units[i])
}

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
