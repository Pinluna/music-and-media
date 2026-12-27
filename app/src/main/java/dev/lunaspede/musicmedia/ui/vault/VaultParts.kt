package dev.lunaspede.musicmedia.ui.vault

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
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
import dev.lunaspede.musicmedia.data.MediaRepository
import dev.lunaspede.musicmedia.data.MediaType
import dev.lunaspede.musicmedia.data.MusicRepository
import dev.lunaspede.musicmedia.data.Track
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.components.VoidBackground
import dev.lunaspede.musicmedia.vault.VaultItem
import dev.lunaspede.musicmedia.vault.VaultMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun VaultMediaViewer(
    item: VaultItem,
    onClose: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    BackHandler { onClose() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (item.type == VaultMediaType.IMAGE) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(item.uri(context)).crossfade(true).build(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val exo = remember(item.id) {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(ExoMediaItem.fromUri(item.uri(context)))
                    prepare()
                    playWhenReady = false
                }
            }
            DisposableEffect(item.id) { onDispose { exo.release() } }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exo
                        useController = true
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // top bar
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onRestore) { Icon(Icons.Rounded.Unarchive, contentDescription = "Restore", tint = Color(0xFFB9A7FF)) }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFFF8A9E)) }
        }
        // name
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x88000000)).navigationBarsPadding().padding(12.dp)) {
            Text(item.displayName, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun VaultAudioPlayer(item: VaultItem, onClose: () -> Unit) {
    val context = LocalContext.current
    BackHandler { onClose() }
    val exo = remember(item.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(item.uri(context)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(item.id) { onDispose { exo.release() } }

    Box(Modifier.fillMaxSize()) {
        VoidBackground(Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth()) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
            }
            Spacer(Modifier.height(40.dp))
            GlassSurface(
                modifier = Modifier.size(220.dp),
                shape = RoundedCornerShape(32.dp),
                strong = true,
                tint = Color(0xFFB9A7FF)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFD8CCFF), modifier = Modifier.size(72.dp))
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(item.displayName, color = Color(0xFFF2F4FF), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(24.dp))
            // Simple controls
            var playing by remember { mutableStateOf(true) }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { exo.seekTo((exo.currentPosition - 10000).coerceAtLeast(0)) }) {
                    Icon(Icons.Rounded.Replay10, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
                GlassSurface(modifier = Modifier.size(64.dp).clip(CircleShape).clickable {
                    if (exo.isPlaying) { exo.pause(); playing = false } else { exo.play(); playing = true }
                }, shape = CircleShape, strong = true, tint = Color(0xFFB9A7FF)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
                IconButton(onClick = {
                    val d = exo.duration
                    val t = exo.currentPosition + 10000
                    exo.seekTo(if (d > 0) t.coerceAtMost(d) else t)
                }) {
                    Icon(Icons.Rounded.Forward10, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}

@Composable
fun AddMediaToVault(
    onClose: () -> Unit,
    onHide: (List<MediaItem>) -> Unit
) {
    val context = LocalContext.current
    val repo = remember { MediaRepository(context) }
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf(setOf<Long>()) }

    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) { repo.loadAllMedia() }
        loading = false
    }
    BackHandler { onClose() }

    Box(Modifier.fillMaxSize()) {
        VoidBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                Text("Add to private", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { onHide(items.filter { it.id in selected }) }, enabled = selected.isNotEmpty()) {
                    Text("Hide (${selected.size})", color = if (selected.isNotEmpty()) Color(0xFFB9A7FF) else Color.Gray)
                }
            }
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color(0xFFB9A7FF)) }
            } else {
                LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    items(items, key = { it.id }) { item ->
                        val isSel = item.id in selected
                        Box(Modifier.aspectRatio(1f).background(Color(0xFF10131D)).clickable {
                            selected = if (isSel) selected - item.id else selected + item.id
                        }) {
                            AsyncImage(model = ImageRequest.Builder(context).data(item.uri).crossfade(true).build(), contentDescription = item.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            if (isSel) {
                                Box(Modifier.fillMaxSize().background(Color(0x55B9A7FF)))
                                Icon(Icons.Rounded.CheckCircle, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp))
                            }
                            if (item.type == MediaType.VIDEO) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddMusicToVault(
    onClose: () -> Unit,
    onHide: (List<Track>) -> Unit
) {
    val context = LocalContext.current
    val repo = remember { MusicRepository(context) }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf(setOf<Long>()) }

    LaunchedEffect(Unit) {
        tracks = withContext(Dispatchers.IO) { repo.loadTracks() }
        loading = false
    }
    BackHandler { onClose() }

    Box(Modifier.fillMaxSize()) {
        VoidBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White) }
                Text("Add to private", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { onHide(tracks.filter { it.id in selected }) }, enabled = selected.isNotEmpty()) {
                    Text("Hide (${selected.size})", color = if (selected.isNotEmpty()) Color(0xFFB9A7FF) else Color.Gray)
                }
            }
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color(0xFFB9A7FF)) }
            } else {
                LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tracks, key = { it.id }) { track ->
                        val isSel = track.id in selected
                        GlassSurface(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { selected = if (isSel) selected - track.id else selected + track.id }, shape = RoundedCornerShape(16.dp), tint = if (isSel) Color(0xFFB9A7FF) else Color.White, strong = isSel) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x33B9A7FF)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFD8CCFF)) }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, color = Color(0x99C9D1E6), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (isSel) Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFFB9A7FF))
                            }
                        }
                    }
                }
            }
        }
    }
}
