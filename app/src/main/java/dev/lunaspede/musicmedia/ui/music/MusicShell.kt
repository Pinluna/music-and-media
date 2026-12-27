package dev.lunaspede.musicmedia.ui.music

import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.lunaspede.musicmedia.data.*
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dev.lunaspede.musicmedia.player.PlayerController
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.components.LiquidBackground
import dev.lunaspede.musicmedia.ui.theme.*

private enum class MusicTab(val label: String) {
    TRACKS("Tracks"), ALBUMS("Albums"), ARTISTS("Artists"),
    PLAYLISTS("Playlists"), FOLDERS("Folders"), GENRES("Genres"), RECENT("Recent"), TOP("Most played")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicShell(
    player: PlayerController,
    onBackHome: () -> Unit,
    onRequestPermission: () -> Unit = {},
    openNowPlayingRequest: Int = 0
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
    var dataVersion by remember { mutableIntStateOf(0) }

    var toolsMenu by remember { mutableStateOf(false) }
    var showEq by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var playlistPickerTrack by remember { mutableStateOf<Long?>(null) }
    var openPlaylist by remember { mutableStateOf<String?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var renamePlaylist by remember { mutableStateOf<String?>(null) }
    var openGenre by remember { mutableStateOf<String?>(null) }
    var lyricsTrack by remember { mutableStateOf<Track?>(null) }
    val needsAudioPermission = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) {
        val t = repo.loadTracks()
        tracks = t
        albums = repo.buildAlbums(t)
        artists = repo.buildArtists(t)
        loading = false
    }

    LaunchedEffect(openNowPlayingRequest) {
        if (openNowPlayingRequest > 0) {
            showNowPlaying = true
        }
    }

    val filteredTracks = remember(tracks, query, sortMode, showFavoritesOnly, favVersion) {
        var list = if (query.isBlank()) tracks else tracks.filter {
            it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
        }
        if (showFavoritesOnly) {
            val favs = prefs.favoriteIds()
            list = list.filter { favs.contains(it.id.toString()) }
        }
        when (sortMode) {
            "artist" -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist })
            "date" -> list.sortedByDescending { it.dateAdded }
            "duration" -> list.sortedByDescending { it.durationMs }
            else -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        }
    }
    val filteredAlbums = remember(albums, query) {
        if (query.isBlank()) albums else albums.filter { it.name.contains(query, true) || it.artist.contains(query, true) }
    }
    val filteredArtists = remember(artists, query) {
        if (query.isBlank()) artists else artists.filter { it.name.contains(query, true) }
    }
    val playlists = remember(dataVersion) { prefs.playlists() }
    val folders = remember(tracks) { tracks.groupBy { it.folderName }.toList().sortedBy { it.first } }
    val recentTracks = remember(dataVersion, tracks) {
        val byId = tracks.associateBy { it.id }
        prefs.recentlyPlayed().mapNotNull { byId[it] }
    }
    val genres = remember(tracks) { repo.buildGenres(tracks) }
    val topTracks = remember(dataVersion, tracks) {
        val counts = prefs.playCounts()
        val byId = tracks.associateBy { it.id }
        counts.entries.sortedByDescending { it.value }.mapNotNull { byId[it.key.toLongOrNull() ?: -1L] }
    }

    fun bumpData() { dataVersion++ }

    BackHandler(enabled = true) {
        when {
            showNowPlaying -> showNowPlaying = false
            showEq || showSleep || showSpeed || showCreatePlaylist || menuTrack != null || playlistPickerTrack != null || renamePlaylist != null || lyricsTrack != null -> {
                showEq = false; showSleep = false; showSpeed = false; showCreatePlaylist = false
                menuTrack = null; playlistPickerTrack = null; renamePlaylist = null; lyricsTrack = null
            }
            openPlaylist != null -> openPlaylist = null
            openFolder != null -> openFolder = null
            openGenre != null -> openGenre = null
            selectedTab != MusicTab.TRACKS || query.isNotEmpty() || showFavoritesOnly -> {
                query = ""; selectedTab = MusicTab.TRACKS; showFavoritesOnly = false
            }
            else -> onBackHome()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackground(Modifier.fillMaxSize(), accentA = Accent, accentB = Color(0xFF7AC6FF))

        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackHome) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Home", tint = TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    val title = when {
                        openPlaylist != null -> openPlaylist!!
                        openFolder != null -> openFolder!!
                        else -> "Music"
                    }
                    Text(title, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${tracks.size} songs", color = TextSecondary, fontSize = 12.sp)
                }
                IconButton(onClick = { if (tracks.isNotEmpty()) player.playTracks(tracks.shuffled(), 0) }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle all", tint = Accent)
                }
                Box {
                    IconButton(onClick = { toolsMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Sound tools", tint = TextPrimary)
                    }
                    DropdownMenu(expanded = toolsMenu, onDismissRequest = { toolsMenu = false }) {
                        DropdownMenuItem(text = { Text("Equalizer") }, onClick = { toolsMenu = false; showEq = true })
                        DropdownMenuItem(text = { Text("Sleep timer") }, onClick = { toolsMenu = false; showSleep = true })
                        DropdownMenuItem(text = { Text("Playback speed") }, onClick = { toolsMenu = false; showSpeed = true })
                        DropdownMenuItem(text = { Text("New playlist") }, onClick = { toolsMenu = false; showCreatePlaylist = true })
                    }
                }
            }

            if (needsAudioPermission) {
                GlassSurface(modifier = Modifier.padding(horizontal = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Audio access is off", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = onRequestPermission) { Text("Allow", color = Accent) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            GlassSurface(modifier = Modifier.padding(horizontal = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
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

            Spacer(Modifier.height(10.dp))

            if (openPlaylist == null && openFolder == null && openGenre == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MusicTab.values().forEach { tab ->
                        val selected = tab == selectedTab
                        GlassSurface(
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { selectedTab = tab },
                            shape = RoundedCornerShape(14.dp),
                            strong = selected
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(if (selected) Accent.copy(alpha = 0.18f) else Color.Transparent)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(tab.label, color = if (selected) Accent else TextSecondary, fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                    if (selectedTab == MusicTab.TRACKS) {
                        IconButton(onClick = { showFavoritesOnly = !showFavoritesOnly }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                if (showFavoritesOnly) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorites only",
                                tint = if (showFavoritesOnly) AccentWarm else TextSecondary
                            )
                        }
                        var sortMenu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { sortMenu = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort", tint = TextSecondary)
                            }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                listOf("title" to "Title", "artist" to "Artist", "date" to "Date added", "duration" to "Duration").forEach { (k, label) ->
                                    DropdownMenuItem(
                                        text = { Text(if (sortMode == k) "$label ✓" else label) },
                                        onClick = { sortMode = k; prefs.setSortMode(k); sortMenu = false }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                    openPlaylist != null -> {
                        val plTracks = playlists[openPlaylist].orEmpty().mapNotNull { id -> tracks.find { it.id == id } }
                        key(favVersion, dataVersion) {
                            TrackList(
                                tracks = plTracks,
                                current = player.currentTrack,
                                isFavorite = { prefs.isFavorite(it.id) },
                                onToggleFavorite = { t -> prefs.toggleFavorite(t.id); favVersion++ },
                                onPlay = { t -> player.playTrack(t, plTracks) },
                                onMore = { menuTrack = it },
                                header = {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                                        Button(
                                            onClick = { if (plTracks.isNotEmpty()) player.playTracks(plTracks, 0) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Accent.copy(alpha = 0.22f), contentColor = Accent)
                                        ) { Text("Play all") }
                                        Spacer(Modifier.weight(1f))
                                        TextButton(onClick = { renamePlaylist = openPlaylist }) { Text("Rename", color = TextSecondary) }
                                        TextButton(onClick = { prefs.deletePlaylist(openPlaylist!!); openPlaylist = null; bumpData() }) {
                                            Text("Delete", color = Color(0xFFFF6B6B))
                                        }
                                    }
                                }
                            )
                        }
                    }
                    openGenre != null -> {
                        val gTracks = tracks.filter { it.genre == openGenre }
                        key(favVersion) {
                            TrackList(
                                tracks = gTracks,
                                current = player.currentTrack,
                                isFavorite = { prefs.isFavorite(it.id) },
                                onToggleFavorite = { t -> prefs.toggleFavorite(t.id); favVersion++ },
                                onPlay = { t -> player.playTrack(t, gTracks) },
                                onMore = { menuTrack = it },
                                header = {
                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                                        Button(
                                            onClick = { if (gTracks.isNotEmpty()) player.playTracks(gTracks, 0) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Accent.copy(alpha = 0.22f), contentColor = Accent)
                                        ) { Text("Play genre") }
                                    }
                                }
                            )
                        }
                    }
                    openFolder != null -> {
                        val fTracks = tracks.filter { it.folderName == openFolder }
                        key(favVersion) {
                            TrackList(
                                tracks = fTracks,
                                current = player.currentTrack,
                                isFavorite = { prefs.isFavorite(it.id) },
                                onToggleFavorite = { t -> prefs.toggleFavorite(t.id); favVersion++ },
                                onPlay = { t -> player.playTrack(t, fTracks) },
                                onMore = { menuTrack = it },
                                header = {
                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                                        Button(
                                            onClick = { if (fTracks.isNotEmpty()) player.playTracks(fTracks, 0) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Accent.copy(alpha = 0.22f), contentColor = Accent)
                                        ) { Text("Play folder") }
                                    }
                                }
                            )
                        }
                    }
                    selectedTab == MusicTab.TRACKS -> key(favVersion) {
                        TrackList(
                            tracks = filteredTracks,
                            current = player.currentTrack,
                            isFavorite = { prefs.isFavorite(it.id) },
                            onToggleFavorite = { t -> prefs.toggleFavorite(t.id); favVersion++ },
                            onPlay = { t -> player.playTrack(t, filteredTracks) },
                            onMore = { menuTrack = it }
                        )
                    }
                    selectedTab == MusicTab.ALBUMS -> AlbumGrid(
                        albums = filteredAlbums,
                        onOpen = { album -> tracks.filter { it.albumId == album.id }.let { if (it.isNotEmpty()) player.playTracks(it, 0) } }
                    )
                    selectedTab == MusicTab.ARTISTS -> ArtistList(
                        artists = filteredArtists,
                        onOpen = { artist -> tracks.filter { it.artist == artist.name }.let { if (it.isNotEmpty()) player.playTracks(it, 0) } }
                    )
                    selectedTab == MusicTab.PLAYLISTS -> PlaylistList(
                        playlists = playlists,
                        tracks = tracks,
                        onCreate = { showCreatePlaylist = true },
                        onOpen = { openPlaylist = it },
                        onDelete = { prefs.deletePlaylist(it); bumpData() }
                    )
                    selectedTab == MusicTab.FOLDERS -> FolderList(
                        folders = folders,
                        onOpen = { openFolder = it }
                    )
                    selectedTab == MusicTab.GENRES -> GenreList(
                        genres = genres,
                        onOpen = { openGenre = it }
                    )
                    selectedTab == MusicTab.RECENT -> key(dataVersion, favVersion) {
                        TrackList(
                            tracks = recentTracks,
                            current = player.currentTrack,
                            isFavorite = { prefs.isFavorite(it.id) },
                            onToggleFavorite = { t -> prefs.toggleFavorite(t.id); favVersion++ },
                            onPlay = { t -> player.playTrack(t, recentTracks) },
                            onMore = { menuTrack = it }
                        )
                    }
                    selectedTab == MusicTab.TOP -> key(dataVersion, favVersion) {
                        TrackList(
                            tracks = topTracks,
                            current = player.currentTrack,
                            isFavorite = { prefs.isFavorite(it.id) },
                            onToggleFavorite = { t -> prefs.toggleFavorite(t.id); favVersion++ },
                            onPlay = { t -> player.playTrack(t, topTracks) },
                            onMore = { menuTrack = it }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = player.currentTrack != null && !showNowPlaying,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                MiniPlayer(player = player, onExpand = { showNowPlaying = true })
            }
        }

        AnimatedVisibility(
            visible = showNowPlaying,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            NowPlayingScreen(
                player = player,
                onCollapse = { showNowPlaying = false },
                isFavorite = { prefs.isFavorite(it) },
                onToggleFavorite = { id -> prefs.toggleFavorite(id); favVersion++ },
                prefs = prefs
            )
        }
    }

    if (showEq) EqualizerDialog(player) { showEq = false }
    if (showSleep) SleepTimerDialog(player) { showSleep = false }
    if (showSpeed) PlaybackSpeedDialog(player) { showSpeed = false }
    if (showCreatePlaylist) CreatePlaylistDialog(prefs) { bumpData(); showCreatePlaylist = false }
    if (renamePlaylist != null) RenamePlaylistDialog(prefs, renamePlaylist!!) { bumpData(); renamePlaylist = null }
    playlistPickerTrack?.let { PlaylistPickerDialog(prefs, it) { playlistPickerTrack = null; bumpData() } }
    lyricsTrack?.let { LyricsDialog(player, it) { lyricsTrack = null } }

    menuTrack?.let { t ->
        AlertDialog(
            onDismissRequest = { menuTrack = null },
            confirmButton = { TextButton(onClick = { menuTrack = null }) { Text("Close") } },
            title = { Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    listOf(
                        "Add to playlist" to { playlistPickerTrack = t.id },
                        "Lyrics" to { lyricsTrack = t },
                        "Play next" to { player.addToQueue(t, true) },
                        "Add to queue" to { player.addToQueue(t, false) },
                        if (prefs.isFavorite(t.id)) "Remove from favorites" to { prefs.toggleFavorite(t.id); favVersion++ }
                        else "Add to favorites" to { prefs.toggleFavorite(t.id); favVersion++ }
                    ).forEach { (label, action) ->
                        Text(
                            label, color = TextPrimary, fontSize = 15.sp,
                            modifier = Modifier.fillMaxWidth().clickable { menuTrack = null; action() }.padding(vertical = 11.dp)
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun CreatePlaylistDialog(prefs: MusicPrefs, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val n = name.trim()
                if (n.isNotEmpty() && !prefs.playlists().containsKey(n)) {
                    prefs.savePlaylists(prefs.playlists() + (n to emptyList()))
                }
                onDismiss()
            }) { Text("Create", color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("New playlist") },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Playlist name") }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                    focusedBorderColor = Accent, unfocusedBorderColor = Color(0x44FFFFFF)
                )
            )
        }
    )
}

@Composable
private fun RenamePlaylistDialog(prefs: MusicPrefs, old: String, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(old) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { prefs.renamePlaylist(old, name.trim()); onDismiss() }) { Text("Save", color = Accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Rename playlist") },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Playlist name") }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary,
                    focusedBorderColor = Accent, unfocusedBorderColor = Color(0x44FFFFFF)
                )
            )
        }
    )
}

@Composable
private fun TrackList(
    tracks: List<Track>,
    current: Track?,
    isFavorite: (Track) -> Boolean,
    onToggleFavorite: (Track) -> Unit,
    onPlay: (Track) -> Unit,
    onMore: (Track) -> Unit,
    header: (@Composable () -> Unit)? = null
) {
    if (tracks.isEmpty()) {
        EmptyState("No songs found", "Your music will appear here.")
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (header != null) item { header() }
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
                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A2430))
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, color = if (active) Accent else TextPrimary, fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text("${track.artist} • ${track.album}", color = TextSecondary, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onToggleFavorite(track) }, modifier = Modifier.size(34.dp)) {
                    val fav = isFavorite(track)
                    Icon(
                        if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (fav) AccentWarm else TextTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Text(formatDuration(track.durationMs), color = TextTertiary, fontSize = 12.sp)
                IconButton(onClick = { onMore(track) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = TextTertiary, modifier = Modifier.size(18.dp))
                }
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
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable { onOpen(album) },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current).data(album.artUri).crossfade(true).build(),
                                contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF1A2430))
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
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpen(artist) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(52.dp).clip(CircleShape)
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

@Composable
private fun PlaylistList(
    playlists: Map<String, List<Long>>,
    tracks: List<Track>,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            GlassSurface(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onCreate() }, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Accent)
                    Spacer(Modifier.width(12.dp))
                    Text("Create new playlist", color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (playlists.isEmpty()) {
            item {
                Text("No playlists yet. Create one to organize your favorites.", color = TextSecondary, fontSize = 14.sp,
                    modifier = Modifier.padding(16.dp))
            }
        }
        items(playlists.toList(), key = { it.first }) { (name, ids) ->
            val firstTrack = ids.mapNotNull { id -> tracks.find { it.id == id } }.firstOrNull()
            GlassSurface(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpen(name) }, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(firstTrack?.albumArtUri).crossfade(true).build(),
                        contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A2430))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${ids.size} songs", color = TextSecondary, fontSize = 12.sp)
                    }
                    IconButton(onClick = { onDelete(name) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = TextTertiary)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun FolderList(
    folders: List<Pair<String, List<Track>>>,
    onOpen: (String) -> Unit
) {
    if (folders.isEmpty()) { EmptyState("No folders", "Music folders on your device appear here."); return }
    LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(folders, key = { it.first }) { (name, list) ->
            GlassSurface(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpen(name) }, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(Accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Folder, contentDescription = null, tint = Accent, modifier = Modifier.size(28.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${list.size} songs", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextTertiary)
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun GenreList(
    genres: List<Pair<String, List<Track>>>,
    onOpen: (String) -> Unit
) {
    if (genres.isEmpty()) {
        EmptyState("No genres found", "Genre tags from your songs appear here.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(genres, key = { it.first }) { (name, list) ->
            GlassSurface(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpen(name) }, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(Accent2.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Accent2, modifier = Modifier.size(26.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${list.size} songs", color = TextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextTertiary)
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}
