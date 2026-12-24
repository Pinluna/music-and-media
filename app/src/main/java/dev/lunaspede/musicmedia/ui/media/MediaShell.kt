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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.lunaspede.musicmedia.data.*
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.components.LiquidBackground
import dev.lunaspede.musicmedia.ui.theme.*
import kotlinx.coroutines.launch
import android.provider.MediaStore

private enum class MediaTab(val label: String) { PHOTOS("Photos"), ALBUMS("Albums") }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaShell(onBackHome: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { MediaRepository(context) }
    val scope = rememberCoroutineScope()

    var allItems by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var sections by remember { mutableStateOf<List<DaySection>>(emptyList()) }
    var buckets by remember { mutableStateOf<List<MediaBucket>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var tab by remember { mutableStateOf(MediaTab.PHOTOS) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) } // index into allItems
    var openBucketId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingDeleteNextIndex by remember { mutableStateOf<Int?>(null) }
    var mediaQuery by remember { mutableStateOf("") }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }

    suspend fun reload() {
        val items = repo.loadAllMedia()
        allItems = items
        sections = repo.groupByDay(items)
        buckets = repo.buildBuckets(items)
        loading = false
    }

    LaunchedEffect(Unit) { reload() }

    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val next = pendingDeleteNextIndex
            scope.launch {
                reload()
                viewerIndex = next?.let { n -> if (allItems.isEmpty()) null else n.coerceIn(0, (allItems.size - 2).coerceAtLeast(0)) }
            }
        }
        pendingDeleteUri = null
        pendingDeleteNextIndex = null
    }

    fun requestDelete(item: MediaItem, nextIndex: Int?) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val pi = MediaStore.createDeleteRequest(context.contentResolver, listOf(item.uri))
            pendingDeleteUri = item.uri
            pendingDeleteNextIndex = nextIndex
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else {
            try {
                context.contentResolver.delete(item.uri, null, null)
                scope.launch { reload() }
            } catch (_: Exception) { }
        }
    }

    fun requestDeleteMany(itemsToDelete: List<MediaItem>) {
        if (itemsToDelete.isEmpty()) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val pi = MediaStore.createDeleteRequest(context.contentResolver, itemsToDelete.map { it.uri })
            pendingDeleteNextIndex = null
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else {
            itemsToDelete.forEach { runCatching { context.contentResolver.delete(it.uri, null, null) } }
            scope.launch { reload() }
        }
        selectionMode = false
        selectedIds = emptySet()
    }

    BackHandler(enabled = true) {
        when {
            viewerIndex != null -> viewerIndex = null
            selectionMode -> { selectionMode = false; selectedIds = emptySet() }
            mediaQuery.isNotEmpty() -> mediaQuery = ""
            openBucketId != null -> openBucketId = null
            else -> onBackHome()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackground(Modifier.fillMaxSize(), accentA = Accent2, accentB = Accent)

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
                IconButton(onClick = {
                    when {
                        openBucketId != null -> openBucketId = null
                        else -> onBackHome()
                    }
                }) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Column(Modifier.weight(1f)) {
                    val title = if (selectionMode) "${selectedIds.size} selected" else if (openBucketId != null) buckets.find { it.id == openBucketId }?.name ?: "Album" else "Media"
                    Text(title, color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    val count = if (openBucketId != null) allItems.count { it.bucketId == openBucketId } else allItems.size
                    Text("$count items", color = TextSecondary, fontSize = 13.sp)
                }
                if (selectionMode) {
                    IconButton(onClick = {
                        requestDeleteMany(allItems.filter { selectedIds.contains("${it.type}_${it.id}") })
                    }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete selected", tint = TextPrimary) }
                    IconButton(onClick = { selectionMode = false; selectedIds = emptySet() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel selection", tint = TextPrimary)
                    }
                } else {
                    IconButton(onClick = { selectionMode = true }) {
                        Icon(Icons.Rounded.Checklist, contentDescription = "Select", tint = TextPrimary)
                    }
                }
            }

            // Search bar
            GlassSurface(
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
            Spacer(Modifier.height(10.dp))

            // Tabs (hidden when inside a bucket)
            if (openBucketId == null) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Text(t.label, color = if (selected) Accent2 else TextSecondary, fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent2)
                    }
                    openBucketId != null || mediaQuery.isNotEmpty() -> {
                        val list = allItems.filter { item ->
                            (openBucketId == null || item.bucketId == openBucketId) &&
                            (mediaQuery.isBlank() || item.displayName.contains(mediaQuery, true) || item.bucketName.contains(mediaQuery, true))
                        }
                        PhotoGrid(
                            items = list,
                            selectionMode = selectionMode,
                            isSelected = { selectedIds.contains("${it.type}_${it.id}") },
                            onToggleSelect = {
                                val key = "${it.type}_${it.id}"
                                selectedIds = if (selectedIds.contains(key)) selectedIds - key else selectedIds + key
                            },
                            onOpen = { item -> viewerIndex = allItems.indexOfFirst { it.id == item.id && it.type == item.type } }
                        )
                    }
                    tab == MediaTab.PHOTOS -> {
                        if (sections.isEmpty()) EmptyMediaState() else PhotoTimeline(
                            sections = sections,
                            selectionMode = selectionMode,
                            isSelected = { selectedIds.contains("${it.type}_${it.id}") },
                            onToggleSelect = {
                                val key = "${it.type}_${it.id}"
                                selectedIds = if (selectedIds.contains(key)) selectedIds - key else selectedIds + key
                            },
                            onOpen = { item -> viewerIndex = allItems.indexOfFirst { it.id == item.id && it.type == item.type } }
                        )
                    }
                    tab == MediaTab.ALBUMS -> {
                        if (buckets.isEmpty()) EmptyMediaState() else AlbumBuckets(buckets = buckets, onOpen = { openBucketId = it.id })
                    }
                }
            }
        }

        // Viewer overlay
        val idx = viewerIndex
        if (idx != null && idx in allItems.indices) {
            MediaViewer(
                items = allItems,
                startIndex = idx,
                onClose = { viewerIndex = null },
                onDelete = { item, nextIndex -> requestDelete(item, nextIndex) }
            )
        }
    }
}

@Composable
private fun PhotoTimeline(
    sections: List<DaySection>,
    selectionMode: Boolean,
    isSelected: (MediaItem) -> Boolean,
    onToggleSelect: (MediaItem) -> Unit,
    onOpen: (MediaItem) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        sections.forEach { section ->
            item(key = "h_${section.key}") {
                Text(
                    section.label,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
            // grid rows of 3
            val rows = section.items.chunked(3)
            items(rows.size, key = { "r_${section.key}_$it" }) { rowIndex ->
                val row = rows[rowIndex]
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    row.forEach { item ->
                        MediaThumb(
                            item = item,
                            selectionMode = selectionMode,
                            selected = isSelected(item),
                            onToggleSelect = { onToggleSelect(item) },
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
    selectionMode: Boolean,
    isSelected: (MediaItem) -> Boolean,
    onToggleSelect: (MediaItem) -> Unit,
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
                selectionMode = selectionMode,
                selected = isSelected(item),
                onToggleSelect = { onToggleSelect(item) },
                onClick = { onOpen(item) },
                modifier = Modifier.aspectRatio(1f)
            )
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun MediaThumb(
    item: MediaItem,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color(0xFF141C24))
            .then(if (selectionMode) Modifier.clickable { onToggleSelect() } else Modifier.clickable { onClick() })
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(item.uri).crossfade(true).size(360).build(),
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Accent2.copy(alpha = 0.25f))
                    .border(2.dp, Accent2)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Accent2),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
            }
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
            GlassSurface(
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { onOpen(bucket) },
                shape = RoundedCornerShape(20.dp)
            ) {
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
