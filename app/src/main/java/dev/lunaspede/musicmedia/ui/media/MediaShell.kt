package dev.lunaspede.musicmedia.ui.media

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import dev.lunaspede.musicmedia.media.MediaSaver
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.components.LiquidBackground
import dev.lunaspede.musicmedia.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.provider.MediaStore
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

private enum class MediaTab(val label: String) { PHOTOS("Photos"), ALBUMS("Albums"), FAVORITES("Favorites"), TRASH("Trash") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaShell(onBackHome: () -> Unit, onRequestPermission: () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { MediaRepository(context) }
    val prefs = remember { MediaPrefs(context) }

    var allItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var sections by remember { mutableStateOf<List<DaySection>>(emptyList()) }
    var buckets by remember { mutableStateOf<List<MediaBucket>>(emptyList()) }
    var trash by remember { mutableStateOf(prefs.trash()) }
    var loading by remember { mutableStateOf(true) }
    var tab by remember { mutableStateOf(MediaTab.PHOTOS) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var openBucketId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteNextIndex by remember { mutableStateOf<Int?>(null) }
    var mediaQuery by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var editingItem by remember { mutableStateOf<MediaItem?>(null) }
    var slideshow by remember { mutableStateOf<Int?>(null) } // index into allItems
    var contextItem by remember { mutableStateOf<MediaItem?>(null) }
    var viewMenu by remember { mutableStateOf(false) }
    var favVersion by remember { mutableIntStateOf(0) }
    var showCollage by remember { mutableStateOf(false) }
    var showSlideSettings by remember { mutableStateOf(false) }
    val needsMediaPermission = Build.VERSION.SDK_INT >= 33 &&
        (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED ||
         ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED)

    suspend fun reload() {
        var items = repo.loadAllMedia()
        val ascending = prefs.sortOrder() == "asc"
        items = when (prefs.sortBy()) {
            "name" -> if (ascending) items.sortedBy { it.displayName.lowercase() }
                      else items.sortedByDescending { it.displayName.lowercase() }
            "size" -> if (ascending) items.sortedBy { it.size } else items.sortedByDescending { it.size }
            else -> if (ascending) items.sortedBy { if (it.dateTaken > 0) it.dateTaken else it.dateAdded * 1000L } else items
        }
        allItems = items
        sections = when (prefs.groupBy()) {
            "month" -> groupByPeriod(items, "yyyy-MM")
            "year" -> groupByPeriod(items, "yyyy")
            else -> repo.groupByDay(items)
        }
        buckets = repo.buildBuckets(items)
        trash = prefs.trash()
        loading = false
    }

    LaunchedEffect(Unit) { reload() }

    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val next = pendingDeleteNextIndex
            scope.launch { reload() }
            viewerIndex = next?.let { n -> if (allItems.isEmpty()) null else n.coerceIn(0, (allItems.size - 1).coerceAtLeast(0)) }
        }
        pendingDeleteNextIndex = null
    }

    fun requestDelete(itemsToDelete: List<MediaItem>, nextIndex: Int? = null) {
        if (itemsToDelete.isEmpty()) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val pi = MediaStore.createDeleteRequest(context.contentResolver, itemsToDelete.map { it.uri })
            pendingDeleteNextIndex = nextIndex
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else {
            itemsToDelete.forEach { runCatching { context.contentResolver.delete(it.uri, null, null) } }
            scope.launch { reload() }
        }
    }

    fun moveToTrash(itemsToMove: List<MediaItem>) {
        var moved = 0
        itemsToMove.forEach { if (MediaSaver.moveToTrash(context, it, prefs)) moved++ }
        if (moved > 0) requestDelete(itemsToMove.take(moved))
        selectionMode = false
        selectedIds = emptySet()
    }

    BackHandler(enabled = true) {
        when {
            showCollage -> showCollage = false
            showSlideSettings -> showSlideSettings = false
            editingItem != null -> editingItem = null
            slideshow != null -> slideshow = null
            contextItem != null -> contextItem = null
            viewerIndex != null -> viewerIndex = null
            selectionMode -> { selectionMode = false; selectedIds = emptySet() }
            mediaQuery.isNotEmpty() -> mediaQuery = ""
            openBucketId != null -> openBucketId = null
            tab != MediaTab.PHOTOS -> tab = MediaTab.PHOTOS
            else -> onBackHome()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackground(Modifier.fillMaxSize(), accentA = Accent2, accentB = Accent)

        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    when {
                        openBucketId != null -> openBucketId = null
                        else -> onBackHome()
                    }
                }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary) }

                Column(Modifier.weight(1f)) {
                    val title = if (selectionMode) "${selectedIds.size} selected"
                    else if (openBucketId != null) buckets.find { it.id == openBucketId }?.name ?: "Album"
                    else "Media"
                    Text(title, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    val count = if (openBucketId != null) allItems.count { it.bucketId == openBucketId } else allItems.size
                    Text("$count items", color = TextSecondary, fontSize = 12.sp)
                }
                if (selectionMode) {
                    IconButton(onClick = {
                        val sel = allItems.filter { selectedIds.contains(prefs.mediaKey(it)) }
                        if (sel.size == 1) editingItem = sel.first()
                        else { requestDelete(sel); selectionMode = false; selectedIds = emptySet() }
                    }) { Icon(Icons.Rounded.Tune, contentDescription = "Edit single", tint = if (selectedIds.size == 1) Accent else TextTertiary) }
                    IconButton(onClick = {
                        moveToTrash(allItems.filter { selectedIds.contains(prefs.mediaKey(it)) })
                    }) { Icon(Icons.Rounded.DeleteSweep, contentDescription = "Move to trash", tint = TextPrimary) }
                    IconButton(onClick = { selectionMode = false; selectedIds = emptySet() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel selection", tint = TextPrimary)
                    }
                } else {
                    // View/sort menu
                    Box {
                        IconButton(onClick = { viewMenu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "View options", tint = TextPrimary) }
                        DropdownMenu(expanded = viewMenu, onDismissRequest = { viewMenu = false }) {
                            listOf("date" to "Sort by date", "name" to "Sort by name", "size" to "Sort by size").forEach { (k, label) ->
                                DropdownMenuItem(
                                    text = { Text(if (prefs.sortBy() == k) "$label ✓" else label) },
                                    onClick = { prefs.setSortBy(k); viewMenu = false; scope.launch { reload() } }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (prefs.sortOrder() == "desc") "Descending ✓" else "Ascending") },
                                onClick = { prefs.setSortOrder(if (prefs.sortOrder() == "desc") "asc" else "desc"); viewMenu = false; scope.launch { reload() } }
                            )
                            listOf("day" to "Group by day", "month" to "Group by month", "year" to "Group by year").forEach { (k, label) ->
                                DropdownMenuItem(
                                    text = { Text(if (prefs.groupBy() == k) "$label ✓" else label) },
                                    onClick = { prefs.setGroupBy(k); viewMenu = false; scope.launch { reload() } }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Create collage") },
                                onClick = { viewMenu = false; showCollage = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Slideshow settings") },
                                onClick = { viewMenu = false; showSlideSettings = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Start slideshow") },
                                onClick = { viewMenu = false; if (allItems.isNotEmpty()) slideshow = 0 }
                            )
                            DropdownMenuItem(
                                text = { Text("Select items") },
                                onClick = { viewMenu = false; selectionMode = true }
                            )
                        }
                    }
                }
            }

            if (needsMediaPermission) {
                GlassSurface(modifier = Modifier.padding(horizontal = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Some photos or videos are hidden", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = onRequestPermission) { Text("Allow", color = Accent2) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            // Search
            if (tab != MediaTab.TRASH) {
                GlassSurface(modifier = Modifier.padding(horizontal = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (mediaQuery.isEmpty()) Text("Search photos & videos", color = TextTertiary, fontSize = 14.sp)
                            androidx.compose.foundation.text.BasicTextField(
                                value = mediaQuery,
                                onValueChange = { mediaQuery = it },
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(color = TextPrimary, fontSize = 14.sp),
                                cursorBrush = Brush.verticalGradient(listOf(Accent2, Accent2)),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (mediaQuery.isNotEmpty()) {
                            IconButton(onClick = { mediaQuery = "" }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = TextTertiary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Tabs
            if (openBucketId == null) {
                Row(modifier = Modifier.padding(horizontal = 14.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MediaTab.values().forEach { t ->
                        val selected = t == tab
                        GlassSurface(
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { tab = t },
                            shape = RoundedCornerShape(14.dp),
                            strong = selected
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(if (selected) Accent2.copy(alpha = 0.18f) else Color.Transparent)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(t.label, color = if (selected) Accent2 else TextSecondary, fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent2) }
                    tab == MediaTab.TRASH -> TrashScreen(
                        entries = trash,
                        onRestore = { entry -> if (MediaSaver.restoreFromTrash(context, entry)) { prefs.removeTrash(entry.key); scope.launch { reload() } } },
                        onDeleteForever = { entry -> MediaSaver.deleteTrashPermanently(context, entry); prefs.removeTrash(entry.key); scope.launch { reload() } },
                        onEmpty = {
                            trash.forEach { MediaSaver.deleteTrashPermanently(context, it) }
                            prefs.clearTrash(); scope.launch { reload() }
                        }
                    )
                    openBucketId != null || mediaQuery.isNotEmpty() -> {
                        val list = allItems.filter { item ->
                            (openBucketId == null || item.bucketId == openBucketId) &&
                            (mediaQuery.isBlank() || item.displayName.contains(mediaQuery, true) || item.bucketName.contains(mediaQuery, true))
                        }
                        key(favVersion) {
                            PhotoGrid(
                                items = list,
                                prefs = prefs,
                                selectionMode = selectionMode,
                                isSelected = { selectedIds.contains(prefs.mediaKey(it)) },
                                onToggleSelect = { toggleSelect(prefs, selectedIds, it) { selectedIds = it } },
                                onLongClick = { contextItem = it },
                                onOpen = { item -> viewerIndex = allItems.indexOfFirst { it.id == item.id && it.type == item.type } }
                            )
                        }
                    }
                    tab == MediaTab.FAVORITES -> {
                        val favs = allItems.filter { prefs.isFavorite(it) }
                        key(favVersion) {
                            PhotoGrid(
                                items = favs,
                                prefs = prefs,
                                selectionMode = selectionMode,
                                isSelected = { selectedIds.contains(prefs.mediaKey(it)) },
                                onToggleSelect = { toggleSelect(prefs, selectedIds, it) { selectedIds = it } },
                                onLongClick = { contextItem = it },
                                onOpen = { item -> viewerIndex = allItems.indexOfFirst { it.id == item.id && it.type == item.type } }
                            )
                        }
                    }
                    tab == MediaTab.ALBUMS -> AlbumBuckets(buckets = buckets, onOpen = { openBucketId = it.id })
                    tab == MediaTab.PHOTOS -> {
                        if (sections.isEmpty()) EmptyMediaState() else PhotoTimeline(
                            sections = sections,
                            prefs = prefs,
                            selectionMode = selectionMode,
                            isSelected = { selectedIds.contains(prefs.mediaKey(it)) },
                            onToggleSelect = { toggleSelect(prefs, selectedIds, it) { selectedIds = it } },
                            onLongClick = { contextItem = it },
                            onOpen = { item -> viewerIndex = allItems.indexOfFirst { it.id == item.id && it.type == item.type } }
                        )
                    }
                }
            }
        }

        val idx = viewerIndex
        if (idx != null && idx in allItems.indices) {
            MediaViewer(
                items = allItems,
                startIndex = idx,
                mediaPrefs = prefs,
                onClose = { viewerIndex = null },
                onEdit = { editingItem = it },
                onDelete = { item, next -> requestDelete(listOf(item), next) },
                onFavoriteChanged = { favVersion++ }
            )
        }
    }

    // Context menu on long press
    val ctx = contextItem
    if (ctx != null) {
        AlertDialog(
            onDismissRequest = { contextItem = null },
            confirmButton = { TextButton(onClick = { contextItem = null }) { Text("Close") } },
            title = { Text(ctx.displayName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    listOfNotNull(
                        "Edit" to { editingItem = ctx },
                        if (prefs.isFavorite(ctx)) "Remove favorite" to { prefs.toggleFavorite(ctx); favVersion++ }
                        else "Add to favorites" to { prefs.toggleFavorite(ctx); favVersion++ },
                        "Share" to { shareItem(context, ctx) },
                        if (ctx.type == MediaType.IMAGE) "Set as wallpaper" to { setAsWallpaper(context, ctx) } else null,
                        "Move to trash" to { moveToTrash(listOf(ctx)) },
                        "Delete permanently" to { requestDelete(listOf(ctx)) }
                    ).forEach { (label, action) ->
                        Text(
                            label,
                            color = TextPrimary,
                            fontSize = 15.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { contextItem = null; action() }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            }
        )
    }

    if (showCollage) CollageMaker(items = allItems, onClose = { showCollage = false; scope.launch { reload() } })
    if (showSlideSettings) SlideshowSettingsDialog(
        seconds = prefs.slideshowSeconds(),
        onChange = { prefs.setSlideshowSeconds(it) },
        onStart = { showSlideSettings = false; if (allItems.isNotEmpty()) slideshow = 0 },
        onDismiss = { showSlideSettings = false }
    )
    editingItem?.let { MediaEditor(item = it, onClose = { editingItem = null; scope.launch { reload() }; favVersion++ }) }

    val slideIdx = slideshow
    if (slideIdx != null && allItems.isNotEmpty()) {
        Slideshow(
            items = allItems,
            startIndex = slideIdx.coerceIn(0, allItems.lastIndex),
            seconds = prefs.slideshowSeconds(),
            onClose = { slideshow = null },
            onEdit = { editingItem = it }
        )
    }
}

private fun toggleSelect(prefs: MediaPrefs, current: Set<String>, item: MediaItem, update: (Set<String>) -> Unit) {
    val key = prefs.mediaKey(item)
    update(if (current.contains(key)) current - key else current + key)
}

@Composable
private fun Slideshow(
    items: List<MediaItem>,
    startIndex: Int,
    seconds: Int,
    onClose: () -> Unit,
    onEdit: (MediaItem) -> Unit
) {
    var index by remember { mutableIntStateOf(startIndex) }
    var paused by remember { mutableStateOf(false) }
    BackHandler { onClose() }
    LaunchedEffect(index, paused) {
        if (!paused) {
            delay(seconds * 1000L)
            index = (index + 1) % items.size
        }
    }
    val item = items[index]
    Box(modifier = Modifier.fillMaxSize().background(Color.Black).clickable { onClose() }) {
        when (item.type) {
            MediaType.IMAGE -> AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(item.uri).crossfade(true).build(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            MediaType.VIDEO -> VideoThumbForSlideshow(item)
        }
        Text(
            "${index + 1} / ${items.size}  •  Tap to exit",
            color = Color(0xBBFFFFFF),
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(20.dp)
        )
    }
}

@Composable
private fun VideoThumbForSlideshow(item: MediaItem) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(item.uri).crossfade(true).build(),
        contentDescription = item.displayName,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun TrashScreen(
    entries: List<MediaPrefs.TrashEntry>,
    onRestore: (MediaPrefs.TrashEntry) -> Unit,
    onDeleteForever: (MediaPrefs.TrashEntry) -> Unit,
    onEmpty: () -> Unit
) {
    if (entries.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(10.dp))
                Text("Trash is empty", color = TextPrimary, fontSize = 18.sp)
            }
        }
        return
    }
    Column {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            Text("${entries.size} items", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onEmpty) { Text("Empty trash", color = Color(0xFFFF6B6B)) }
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.key }) { entry ->
                GlassSurface(shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current).data(java.io.File(entry.path)).size(200).build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A2430))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, color = TextPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (entry.type == MediaType.VIDEO) "Video" else "Photo", color = TextSecondary, fontSize = 12.sp)
                        }
                        TextButton(onClick = { onRestore(entry) }) { Text("Restore", color = Accent) }
                        IconButton(onClick = { onDeleteForever(entry) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete forever", tint = Color(0xFFFF6B6B))
                        }
                    }
                }
            }
        }
    }
}

private fun groupByPeriod(items: List<MediaItem>, pattern: String): List<DaySection> {
    val fmt = java.text.SimpleDateFormat(pattern, java.util.Locale.getDefault())
    val labelFmt = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault())
    val yearFmt = java.text.SimpleDateFormat("yyyy", java.util.Locale.getDefault())
    val map = linkedMapOf<String, MutableList<MediaItem>>()
    items.forEach { item ->
        val t = if (item.dateTaken > 0) item.dateTaken else item.dateAdded * 1000L
        val key = fmt.format(java.util.Date(t))
        map.getOrPut(key) { mutableListOf() }.add(item)
    }
    return map.map { (key, list) ->
        val label = if (pattern == "yyyy") yearFmt.format(java.util.Date(list.first().let { if (it.dateTaken > 0) it.dateTaken else it.dateAdded * 1000L }))
        else labelFmt.format(java.util.Date(list.first().let { if (it.dateTaken > 0) it.dateTaken else it.dateAdded * 1000L }))
        DaySection(label = label, key = key, items = list)
    }
}

@Composable
private fun PhotoTimeline(
    sections: List<DaySection>,
    prefs: MediaPrefs,
    selectionMode: Boolean,
    isSelected: (MediaItem) -> Boolean,
    onToggleSelect: (MediaItem) -> Unit,
    onLongClick: (MediaItem) -> Unit,
    onOpen: (MediaItem) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        sections.forEach { section ->
            item(key = "h_${section.key}") {
                Text(section.label, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }
            val rows = section.items.chunked(3)
            items(rows.size, key = { "r_${section.key}_$it" }) { rowIndex ->
                val row = rows[rowIndex]
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.forEach { item ->
                        MediaThumb(
                            item = item,
                            prefs = prefs,
                            selectionMode = selectionMode,
                            selected = isSelected(item),
                            onToggleSelect = { onToggleSelect(item) },
                            onLongClick = { onLongClick(item) },
                            onClick = { onOpen(item) },
                            modifier = Modifier.weight(1f).aspectRatio(1f)
                        )
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

@Composable
private fun PhotoGrid(
    items: List<MediaItem>,
    prefs: MediaPrefs,
    selectionMode: Boolean,
    isSelected: (MediaItem) -> Boolean,
    onToggleSelect: (MediaItem) -> Unit,
    onLongClick: (MediaItem) -> Unit,
    onOpen: (MediaItem) -> Unit
) {
    if (items.isEmpty()) { EmptyMediaState(); return }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(items, key = { "${it.type}_${it.id}" }) { item ->
            MediaThumb(
                item = item,
                prefs = prefs,
                selectionMode = selectionMode,
                selected = isSelected(item),
                onToggleSelect = { onToggleSelect(item) },
                onLongClick = { onLongClick(item) },
                onClick = { onOpen(item) },
                modifier = Modifier.aspectRatio(1f)
            )
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaThumb(
    item: MediaItem,
    prefs: MediaPrefs,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color(0xFF141C24))
            .combinedClickable(
                onClick = { if (selectionMode) onToggleSelect() else onClick() },
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(item.uri).crossfade(true).size(360).build(),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (prefs.isFavorite(item)) {
            Icon(
                Icons.Rounded.Favorite,
                contentDescription = "Favorite",
                tint = Color(0xFFFF8A9E),
                modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(14.dp)
            )
        }
        if (selected) {
            Box(modifier = Modifier.fillMaxSize().background(Accent2.copy(alpha = 0.25f)).border(2.dp, Accent2))
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).clip(CircleShape).background(Accent2),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp)) }
        }
        if (item.type == MediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(formatDuration(item.durationMs), color = Color.White, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun AlbumBuckets(buckets: List<MediaBucket>, onOpen: (MediaBucket) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(buckets, key = { it.id }) { bucket ->
            GlassSurface(modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { onOpen(bucket) }, shape = RoundedCornerShape(20.dp)) {
                Column {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current).data(bucket.coverUri).crossfade(true).size(500).build(),
                        contentDescription = bucket.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF1A2430))
                    )
                    Column(Modifier.padding(12.dp)) {
                        Text(bucket.name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${bucket.count} items", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun EmptyMediaState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(12.dp))
            Text("No photos or videos", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text("Your media will appear here.", color = TextSecondary, fontSize = 14.sp)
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

private fun setAsWallpaper(context: android.content.Context, item: MediaItem) {
    try {
        val intent = Intent(Intent.ACTION_SET_WALLPAPER).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, item.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Set as wallpaper"))
    } catch (_: Exception) { }
}

@Composable
private fun SlideshowSettingsDialog(
    seconds: Int,
    onChange: (Int) -> Unit,
    onStart: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onStart) { Text("Start slideshow", color = Accent2) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        title = { Text("Slideshow settings") },
        text = {
            Column {
                Text("Time per photo", color = TextSecondary, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 5, 8).forEach { s ->
                        FilterChip(
                            selected = seconds == s,
                            onClick = { onChange(s) },
                            label = { Text("${s}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent2.copy(alpha = 0.25f),
                                selectedLabelColor = Accent2
                            )
                        )
                    }
                }
            }
        }
    )
}
