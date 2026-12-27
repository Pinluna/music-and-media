package dev.lunaspede.musicmedia.ui.music

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.lunaspede.musicmedia.data.MusicPrefs
import dev.lunaspede.musicmedia.player.PlayerController
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.components.LiquidBackground
import dev.lunaspede.musicmedia.ui.components.RgbProgressBar
import dev.lunaspede.musicmedia.ui.theme.*
import kotlin.math.min

@Composable
fun MiniPlayer(
    player: PlayerController,
    onExpand: () -> Unit
) {
    val track = player.currentTrack ?: return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable { onExpand() },
            shape = RoundedCornerShape(22.dp),
            strong = true
        ) {
            Column {
                // Animated RGB progress line
                val progress = if (player.durationMs > 0) player.progressMs.toFloat() / player.durationMs.toFloat() else 0f
                RgbProgressBar(
                    progress = progress,
                    height = 4.dp,
                    trackColor = Color(0x18FFFFFF),
                    showIndicator = false,
                    interactive = false,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(track.albumArtUri).crossfade(true).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A2430))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { player.previous() }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary)
                    }
                    FilledIconButton(
                        onClick = { player.togglePlayPause() },
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Accent.copy(alpha = 0.22f), contentColor = Accent),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause"
                        )
                    }
                    IconButton(onClick = { player.next() }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
fun NowPlayingScreen(
    player: PlayerController,
    onCollapse: () -> Unit,
    isFavorite: (Long) -> Boolean = { false },
    onToggleFavorite: (Long) -> Unit = {},
    prefs: MusicPrefs = MusicPrefs(LocalContext.current)
) {
    val track = player.currentTrack
    var showQueue by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showBoost by remember { mutableStateOf(false) }
    BackHandler(enabled = showQueue) { showQueue = false }
    val infinite = rememberInfiniteTransition(label = "np")
    val pulse by infinite.animateFloat(
        initialValue = 0.92f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(4200, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "pulse"
    )
    val rotate by infinite.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Restart),
        label = "rot"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Deep background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF081019), Color(0xFF0C1620), Color(0xFF091018))))
        )
        // Liquid blobs behind art
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(listOf(Accent.copy(alpha = 0.50f), Color.Transparent), center = Offset(size.width * 0.35f, size.height * 0.28f), radius = size.minDimension * 0.55f),
                radius = size.minDimension * 0.55f,
                center = Offset(size.width * 0.35f, size.height * 0.28f)
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Accent2.copy(alpha = 0.38f), Color.Transparent), center = Offset(size.width * 0.78f, size.height * 0.42f), radius = size.minDimension * 0.45f),
                radius = size.minDimension * 0.45f,
                center = Offset(size.width * 0.78f, size.height * 0.42f)
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF7FF0D6).copy(alpha = 0.16f), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 0.85f), radius = size.minDimension * 0.6f),
                radius = size.minDimension * 0.6f,
                center = Offset(size.width * 0.5f, size.height * 0.85f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // header
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Collapse", tint = TextPrimary, modifier = Modifier.size(30.dp))
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NOW PLAYING", color = TextTertiary, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Medium)
                    Text("From your library", color = TextSecondary, fontSize = 12.sp)
                }
                Spacer(Modifier.size(48.dp))
            }

            Spacer(Modifier.height(18.dp))

            // Art with liquid ring (scales for landscape screens)
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.weight(1f, fill = false),
                contentAlignment = Alignment.Center
            ) {
                val artSize = minOf(300.dp, maxWidth * 0.6f, maxHeight * 0.95f)
                val discSize = artSize * 0.875f
                val imageSize = artSize * 0.81f
                var dragX by remember { mutableFloatStateOf(0f) }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(artSize)
                        .pointerInput(track?.id) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { _, amount -> dragX += amount },
                                onDragEnd = {
                                    if (dragX < -90f) player.next()
                                    else if (dragX > 90f) player.previous()
                                    dragX = 0f
                                },
                                onDragCancel = { dragX = 0f }
                            )
                        }
                        .graphicsLayer { translationX = dragX.coerceIn(-70f, 70f) }
                ) {
                    Canvas(modifier = Modifier.size(artSize).graphicsLayer { scaleX = pulse; scaleY = pulse }) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                listOf(Accent.copy(alpha = 0.7f), Accent2.copy(alpha = 0.5f), Color(0xFF7FF0D6).copy(alpha = 0.4f), Accent.copy(alpha = 0.7f))
                            ),
                            radius = size.minDimension / 2f - 4.dp.toPx(),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    GlassSurface(
                        modifier = Modifier.size(discSize),
                        shape = CircleShape,
                        strong = true
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current).data(track?.albumArtUri).crossfade(true).build(),
                                contentDescription = "Album art",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(imageSize)
                                    .clip(CircleShape)
                                    .background(Color(0xFF18222D))
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xCC0A1017))
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            // Title / artist
            Text(
                text = track?.title ?: "Nothing playing",
                color = TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee()
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(
                    text = listOfNotNull(track?.artist, track?.album).joinToString("  •  ").ifEmpty { "Pick a song to start" },
                    color = TextSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (track != null) {
                    Spacer(Modifier.width(10.dp))
                    IconButton(onClick = { onToggleFavorite(track.id) }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            if (isFavorite(track.id)) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite(track.id)) AccentWarm else TextTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            // Seek (animated RGB strip + minimal glowing music symbol)
            val duration = (player.durationMs.takeIf { it > 0 } ?: track?.durationMs ?: 0L).coerceAtLeast(1L)
            val progress = player.progressMs.coerceIn(0L, duration)
            var scrubbing by remember { mutableStateOf(false) }
            var scrubFrac by remember { mutableFloatStateOf(0f) }
            val shown = if (scrubbing) scrubFrac else (progress.toFloat() / duration.toFloat())
            RgbProgressBar(
                progress = shown,
                height = 5.dp,
                trackColor = Color(0x16FFFFFF),
                showIndicator = true,
                interactive = true,
                onSeek = { frac ->
                    scrubbing = true
                    scrubFrac = frac
                },
                onSeekFinished = { frac ->
                    scrubbing = false
                    player.seekTo((frac * duration).toLong())
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val shownMs = if (scrubbing) (scrubFrac * duration).toLong() else progress
                Text(formatDuration(shownMs), color = TextTertiary, fontSize = 12.sp)
                Text(formatDuration(duration), color = TextTertiary, fontSize = 12.sp)
            }

            Spacer(Modifier.height(14.dp))

            // Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { player.toggleShuffle() }) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (player.shuffleEnabled) Accent else TextSecondary
                    )
                }
                IconButton(onClick = { player.previous() }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = TextPrimary, modifier = Modifier.size(34.dp))
                }
                // Play/pause - liquid glass button
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .shadow(24.dp, CircleShape, ambientColor = Accent, spotColor = Accent)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Accent, Color(0xFF9FD7FF), Accent2.copy(alpha = 0.9f))))
                        .clickable { player.togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color(0xFF06202A),
                        modifier = Modifier.size(38.dp)
                    )
                }
                IconButton(onClick = { player.next() }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = TextPrimary, modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = { player.toggleRepeat() }) {
                    val icon = if (player.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                    Icon(
                        icon,
                        contentDescription = "Repeat",
                        tint = if (player.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) Accent else TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Extra Samsung Music tools
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ExtraTool(Icons.Rounded.Timer, "Timer", player.sleepEndMs > System.currentTimeMillis()) { showSleep = true }
                ExtraTool(Icons.Rounded.GraphicEq, "EQ", player.equalizerOn) { showEq = true }
                ExtraTool(Icons.Rounded.Speed, "Speed", player.currentSpeed != 1f) { showSpeed = true }
                ExtraTool(Icons.Rounded.VolumeUp, "Boost", player.boostPercent != 100) { showBoost = true }
                ExtraTool(Icons.Rounded.Lyrics, "Lyrics", false) { showLyrics = true }
                ExtraTool(Icons.Rounded.PlaylistAdd, "Playlist", false) { showPlaylistPicker = true }
            }

            Spacer(Modifier.height(12.dp))

            // Queue peek / expandable queue
            val queue = player.queue
            if (queue.isNotEmpty()) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showQueue = !showQueue },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (showQueue) Icons.Rounded.ExpandMore else Icons.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Queue (${queue.size})", color = TextSecondary, fontSize = 13.sp)
                            Spacer(Modifier.weight(1f))
                            if (!showQueue) {
                                val nextIndex = player.currentIndex + 1
                                val next = queue.getOrNull(nextIndex)
                                Text(
                                    next?.title ?: "End of queue",
                                    color = TextTertiary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 170.dp)
                                )
                            }
                        }
                        if (showQueue) {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 260.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                itemsIndexed(queue) { idx, qTrack ->
                                    val active = idx == player.currentIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { player.seekToIndex(idx) }
                                            .background(if (active) Accent.copy(alpha = 0.12f) else Color.Transparent)
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (active) "▶" else "${idx + 1}",
                                            color = if (active) Accent else TextTertiary,
                                            fontSize = 12.sp,
                                            modifier = Modifier.width(28.dp)
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(qTrack.title, color = if (active) Accent else TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(qTrack.artist, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Text(formatDuration(qTrack.durationMs), color = TextTertiary, fontSize = 11.sp)
                                        if (!active) {
                                            IconButton(
                                                onClick = { player.removeFromQueue(idx) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Remove from queue", tint = TextTertiary, modifier = Modifier.size(16.dp))
                                            }
                                        } else Spacer(Modifier.size(28.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEq) EqualizerDialog(player) { showEq = false }
    if (showSleep) SleepTimerDialog(player) { showSleep = false }
    if (showSpeed) PlaybackSpeedDialog(player) { showSpeed = false }
    if (showPlaylistPicker && track != null) {
        PlaylistPickerDialog(prefs, track.id) { showPlaylistPicker = false }
    }
    if (showLyrics && track != null) {
        LyricsDialog(player, track) { showLyrics = false }
    }
    if (showBoost) {
        BoostDialog(player.boostPercent, onChange = { player.updateBoostPercent(it) }, onDismiss = { showBoost = false })
    }
}

@Composable
private fun ExtraTool(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { onClick() }.padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (active) Accent else TextSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = if (active) Accent else TextTertiary, fontSize = 10.sp)
    }
}

fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun EmptyState(title: String, subtitle: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = TextSecondary, fontSize = 14.sp)
        }
    }
}
