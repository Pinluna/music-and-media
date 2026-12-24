package dev.lunaspede.musicmedia.ui.media

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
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
import dev.lunaspede.musicmedia.R
import dev.lunaspede.musicmedia.data.MediaItem
import dev.lunaspede.musicmedia.data.MediaPrefs
import dev.lunaspede.musicmedia.data.MediaType
import dev.lunaspede.musicmedia.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MediaViewer(
    items: List<MediaItem>,
    startIndex: Int,
    mediaPrefs: MediaPrefs,
    onClose: () -> Unit,
    onEdit: (MediaItem) -> Unit,
    onDelete: (MediaItem, Int?) -> Unit,
    onFavoriteChanged: () -> Unit = {}
) {
    BackHandler { onClose() }
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    ) { items.size }
    var imageChrome by remember { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var favVersion by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val current = items.getOrNull(pagerState.currentPage)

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
                ZoomableImage(item = item, onTap = { imageChrome = !imageChrome })
            } else {
                GestureVideoPage(
                    item = item,
                    isActive = isCurrent,
                    onClose = onClose
                )
            }
        }

        // Chrome only for images; videos are pure fullscreen gesture-only
        if (current?.type == MediaType.IMAGE) {
            androidx.compose.animation.AnimatedVisibility(
                visible = imageChrome,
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
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close", tint = Color.White)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                current.displayName,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val ts = if (current.dateTaken > 0) current.dateTaken else current.dateAdded * 1000L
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

            androidx.compose.animation.AnimatedVisibility(
                visible = imageChrome,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    key(favVersion) {
                        val fav = mediaPrefs.isFavorite(current)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ViewerAction(icon = Icons.Rounded.Tune, label = "Edit") { onEdit(current) }
                            ViewerAction(
                                icon = if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                label = "Favorite",
                                tint = if (fav) Color(0xFFFF8A9E) else Color.White
                            ) {
                                mediaPrefs.toggleFavorite(current)
                                favVersion++
                                onFavoriteChanged()
                            }
                            ViewerAction(icon = Icons.Rounded.Share, label = "Share") { shareItem(context, current) }
                            ViewerAction(icon = Icons.Rounded.Info, label = "Info") { showInfo = true }
                            ViewerAction(icon = Icons.Rounded.Delete, label = "Delete") { confirmDelete = true }
                        }
                    }
                }
            }
        }
    }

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
private fun ViewerAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint)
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
    val context = LocalContext.current
    val touchSlop = remember { android.view.ViewConfiguration.get(context).scaledTouchSlop }
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(item.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(item.id) { mutableFloatStateOf(0f) }
    var boxSize by remember(item.id) { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }

    fun clampOffsets(s: Float, x: Float, y: Float): Pair<Float, Float> {
        if (s <= 1f) return 0f to 0f
        val maxX = boxSize.width * (s - 1f) / 2f
        val maxY = boxSize.height * (s - 1f) / 2f
        return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = androidx.compose.ui.geometry.Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(item.id) {
                detectTapGestures(
                    onDoubleTap = { pos ->
                        if (scale > 1.05f) {
                            scale = 1f; offsetX = 0f; offsetY = 0f
                        } else {
                            val target = 2.5f
                            val cx = (size.width / 2f - pos.x) * (target - 1f)
                            val cy = (size.height / 2f - pos.y) * (target - 1f)
                            val (nx, ny) = clampOffsets(target, cx, cy)
                            scale = target
                            offsetX = nx
                            offsetY = ny
                        }
                    },
                    onTap = { if (scale <= 1.05f) onTap() }
                )
            }
            .pointerInput(item.id) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var prevSingle = down.position
                        val startPos = down.position
                        var prevDistance = 0f
                        var prevCentroid = Offset.Zero
                        var pinching = false
                        var panning = false
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.any { it.isConsumed }) break
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                val p0 = pressed[0].position
                                val p1 = pressed[1].position
                                val dist = (p0 - p1).getDistance()
                                val centroid = (p0 + p1) / 2f
                                if (!pinching) {
                                    pinching = true
                                    panning = false
                                    prevDistance = dist
                                    prevCentroid = centroid
                                } else {
                                    val oldScale = scale
                                    val factor = if (prevDistance > 4f) (dist / prevDistance) else 1f
                                    val nextScale = (oldScale * factor).coerceIn(1f, 6f)
                                    val ratio = nextScale / oldScale
                                    val focalX = centroid.x - size.width / 2f
                                    val focalY = centroid.y - size.height / 2f
                                    val rawX = focalX - (focalX - offsetX) * ratio + (centroid.x - prevCentroid.x)
                                    val rawY = focalY - (focalY - offsetY) * ratio + (centroid.y - prevCentroid.y)
                                    val (nx, ny) = clampOffsets(nextScale, rawX, rawY)
                                    scale = nextScale
                                    offsetX = nx
                                    offsetY = ny
                                    prevDistance = dist
                                    prevCentroid = centroid
                                }
                                pressed.forEach { it.consume() }
                            } else if (scale > 1.01f) {
                                val pos = pressed[0].position
                                val delta = pos - prevSingle
                                prevSingle = pos
                                if (!panning && (pos - startPos).getDistance() > touchSlop) panning = true
                                if (panning) {
                                    val (nx, ny) = clampOffsets(scale, offsetX + delta.x, offsetY + delta.y)
                                    offsetX = nx
                                    offsetY = ny
                                    pressed.forEach { it.consume() }
                                }
                            }
                        }
                        if (!pinching && scale <= 1.01f) {
                            offsetX = 0f; offsetY = 0f
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(item.uri).crossfade(true).build(),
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

private sealed interface VideoFeedback {
    data object Pause : VideoFeedback
    data object Play : VideoFeedback
    data class Seek(val seconds: Int) : VideoFeedback
}

@Composable
private fun GestureVideoPage(
    item: MediaItem,
    isActive: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val exoPlayer = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(item.uri))
            repeatMode = androidx.media3.common.Player.REPEAT_MODE_OFF
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(isActive) {
        exoPlayer.playWhenReady = isActive
        onDispose { }
    }
    DisposableEffect(item.uri) {
        onDispose { exoPlayer.release() }
    }

    var feedback by remember(item.uri) { mutableStateOf<VideoFeedback?>(null) }
    var feedbackKey by remember(item.uri) { mutableIntStateOf(0) }
    LaunchedEffect(feedbackKey) {
        if (feedback != null) {
            kotlinx.coroutines.delay(650)
            feedback = null
        }
    }

    fun showFeedback(f: VideoFeedback) {
        feedback = f
        feedbackKey++
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    setBackgroundColor(android.graphics.Color.BLACK)
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Invisible gesture layer: double taps only; horizontal drags pass through to HorizontalPager
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.uri) {
                    detectTapGestures(
                        onDoubleTap = { pos ->
                            val w = size.width.toFloat()
                            val x = pos.x / w
                            when {
                                x < 0.33f -> {
                                    exoPlayer.seekTo((exoPlayer.currentPosition - 10_000).coerceAtLeast(0L))
                                    showFeedback(VideoFeedback.Seek(-10))
                                }
                                x > 0.67f -> {
                                    exoPlayer.seekTo((exoPlayer.currentPosition + 10_000).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L)))
                                    showFeedback(VideoFeedback.Seek(10))
                                }
                                else -> {
                                    if (exoPlayer.isPlaying) {
                                        exoPlayer.pause()
                                        showFeedback(VideoFeedback.Pause)
                                    } else {
                                        exoPlayer.play()
                                        showFeedback(VideoFeedback.Play)
                                    }
                                }
                            }
                        }
                    )
                }
        )

        // Transient feedback ripple (auto-hides; no persistent buttons)
        val f = feedback
        if (f != null) {
            key(feedbackKey) {
                Box(
                    modifier = Modifier
                        .align(
                            when (f) {
                                is VideoFeedback.Seek -> if (f.seconds < 0) Alignment.CenterStart else Alignment.CenterEnd
                                else -> Alignment.Center
                            }
                        )
                        .padding(horizontal = 48.dp)
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(Color(0x88000000)),
                    contentAlignment = Alignment.Center
                ) {
                    when (f) {
                        is VideoFeedback.Pause -> Icon(Icons.Rounded.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
                        is VideoFeedback.Play -> Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
                        is VideoFeedback.Seek -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                if (f.seconds < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                            Text("${if (f.seconds > 0) "+" else ""}${f.seconds}s", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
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
