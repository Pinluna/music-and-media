package dev.lunaspede.musicmedia.ui.music

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.lunaspede.musicmedia.data.*
import dev.lunaspede.musicmedia.player.PlayerController
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.components.LiquidBackground
import dev.lunaspede.musicmedia.ui.components.glassBlur
import dev.lunaspede.musicmedia.ui.theme.*
import kotlinx.coroutines.launch
import dev.lunaspede.musicmedia.data.MusicPrefs
import kotlin.math.abs

private enum class MusicTab(val label: String) { TRACKS("Tracks"), ALBUMS("Albums"), ARTISTS("Artists") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicShell(
    player: PlayerController,
    onBackHome: () -> Unit
) {
    val context = LocalContext.current
    val repo = remember { MusicRepository(context) }
    val prefs = remember { MusicPrefs(context) }
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(MusicTab.TRACKS) }
    var sortMode by remember { mutableStateOf(prefs.sortMode()) }
    var showFavoritesOnly by remember { mutableStateOf(false) }
    var favVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val t = repo.loadTracks()
        tracks = t
        albums = repo.buildAlbums(t)
        artists = repo.buildArtists(t)
        loading = false
    }

    val filteredTracks = remember(tracks, query, sortMode, showFavoritesOnly, favVersion) {
        var list = if (query.isBlank()) tracks else tracks.filter {
            it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
        }
        if (showFavoritesOnly) {
            val favs = prefs.favoriteIds()
            list = list.filter { favs.contains(it.id.toString()) }
        }
        list = when (sortMode) {
            "artist" -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist })
            "date" -> list.sortedByDescending { it.dateAdded }
            "duration" -> list.sortedByDescending { it.durationMs }
            else -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        }
        list
    }
    val filteredAlbums = remember(albums, query) {
        if (query.isBlank()) albums else albums.filter { it.name.contains(query, true) || it.artist.contains(query, true) }
    }
    val filteredArtists = remember(artists, query) {
        if (query.isBlank()) artists else artists.filter { it.name.contains(query, true) }
    }

    BackHandler(enabled = true) {
        when {
            showNowPlaying -> showNowPlaying = false
            selectedTab != MusicTab.TRACKS || query.isNotEmpty() -> { query = ""; selectedTab = MusicTab.TRACKS }
            else -> onBackHome()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackground(Modifier.fillMaxSize(), accentA = Accent, accentB = Color(0xFF7AC6FF))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackHome) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Home", tint = TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Music", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("${tracks.size} songs", color = TextSecondary, fontSize = 13.sp)
                }
                IconButton(onClick = {
                    if (tracks.isNotEmpty()) player.playTracks(tracks.shuffled(), 0)
                }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle all", tint = Accent)
                }
            }

            // Search
            GlassSurface(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search songs, albums, artists", color = TextTertiary, fontSize = 14.sp)
                        androidx.compose.foundation.text.BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 14.sp),
                            cursorBrush = Brush.verticalGradient(listOf(Accent, Accent)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = TextTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Tabs + sort/fav controls
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MusicTab.values().forEach { tab ->
                    val selected = tab == selectedTab
                    GlassSurface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedTab = tab },
                        shape = RoundedCornerShape(14.dp),
                        strong = selected
                    ) {
                        Box(
                            modifier = Modifier
                                .background(if (selected) Accent.copy(alpha = 0.18f) else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text(
                                tab.label,
                                color = if (selected) Accent else TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (selectedTab == MusicTab.TRACKS) {
                    IconButton(onClick = { showFavoritesOnly = !showFavoritesOnly }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            if (showFavoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorites",
                            tint = if (showFavoritesOnly) AccentWarm else TextSecondary
                        )
                    }
                    var sortMenu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { sortMenu = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Sort, contentDescription = "Sort", tint = TextSecondary)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            listOf("title" to "Title", "artist" to "Artist", "date" to "Date added", "duration" to "Duration").forEach { (k, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                    sortMode = k; prefs.setSortMode(k); sortMenu = false
                                })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                    selectedTab == MusicTab.TRACKS -> TrackList(
                        tracks = filteredTracks,
                        current = player.currentTrack,
                        isFavorite = { prefs.isFavorite(it.id) },
                        onToggleFavorite = { t -> prefs.toggleFavorite(t.id); favVersion++ },
                        onPlay = { t -> player.playTrack(t, filteredTracks) }
                    )
                    selectedTab == MusicTab.ALBUMS -> AlbumGrid(
                        albums = filteredAlbums,
                        onOpen = { album ->
                            val albumTracks = tracks.filter { it.albumId == album.id }
                            if (albumTracks.isNotEmpty()) player.playTracks(albumTracks, 0)
                        }
                    )
                    selectedTab == MusicTab.ARTISTS -> ArtistList(
                        artists = filteredArtists,
                        onOpen = { artist ->
                            val artistTracks = tracks.filter { it.artist == artist.name }
                            if (artistTracks.isNotEmpty()) player.playTracks(artistTracks, 0)
                        }
                    )
                }
            }

            // Mini player
            AnimatedVisibility(
                visible = player.currentTrack != null && !showNowPlaying,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                MiniPlayer(
                    player = player,
                    onExpand = { showNowPlaying = true }
                )
            }
        }

        // Now playing overlay
        AnimatedVisibility(
            visible = showNowPlaying,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            NowPlayingScreen(
                player = player,
                onCollapse = { showNowPlaying = false },
                isFavorite = { prefs.isFavorite(it) },
                onToggleFavorite = { id -> prefs.toggleFavorite(id); favVersion++ }
            )
        }
    }
}

@Composable
private fun TrackList(
    tracks: List<Track>,
    current: Track?,
    isFavorite: (Track) -> Boolean,
    onToggleFavorite: (Track) -> Unit,
    onPlay: (Track) -> Unit
) {
    if (tracks.isEmpty()) {
        EmptyState("No songs found", "Your music will appear here.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(tracks, key = { it.id }) { track ->
            val active = current?.id == track.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) Accent.copy(alpha = 0.10f) else Color.Transparent)
                    .clickable { onPlay(track) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(track.albumArtUri).crossfade(true).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1A2430))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = if (active) Accent else TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${track.artist} • ${track.album}",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { onToggleFavorite(track) }, modifier = Modifier.size(34.dp)) {
                    val fav = isFavorite(track)
                    Icon(
                        if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (fav) AccentWarm else TextTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(formatDuration(track.durationMs), color = TextTertiary, fontSize = 12.sp)
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun AlbumGrid(albums: List<Album>, onOpen: (Album) -> Unit) {
    if (albums.isEmpty()) { EmptyState("No albums", "Albums from your library show up here."); return }
    LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        items(albums.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { album ->
                    GlassSurface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onOpen(album) },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current).data(album.artUri).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .background(Color(0xFF1A2430))
                            )
                            Column(Modifier.padding(12.dp)) {
                                Text(album.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(album.artist, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun ArtistList(artists: List<Artist>, onOpen: (Artist) -> Unit) {
    if (artists.isEmpty()) { EmptyState("No artists", "Artists from your library show up here."); return }
    LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(artists, key = { it.id }) { artist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onOpen(artist) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Accent.copy(alpha = 0.35f), Accent2.copy(alpha = 0.25f)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(artist.name.take(1).uppercase(), color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(artist.name, color = TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${artist.albumCount} albums • ${artist.trackCount} songs", color = TextSecondary, fontSize = 12.sp)
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextTertiary)
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}
