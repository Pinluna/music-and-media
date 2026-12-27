package dev.lunaspede.musicmedia.ui.vault

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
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
import dev.lunaspede.musicmedia.ui.theme.*
import dev.lunaspede.musicmedia.vault.VaultAuth
import dev.lunaspede.musicmedia.vault.VaultItem
import dev.lunaspede.musicmedia.vault.VaultManager
import dev.lunaspede.musicmedia.vault.VaultMediaType
import dev.lunaspede.musicmedia.vault.VaultStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class VaultTab { MEDIA, MUSIC }

@Composable
fun VaultScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val store = remember { VaultStore(context) }
    var unlocked by remember { mutableStateOf(false) }
    var pinSet by remember { mutableStateOf(store.hasPin()) }
    var pinInput by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(VaultTab.MEDIA) }
    var items by remember { mutableStateOf(store.items()) }
    var showAddMedia by remember { mutableStateOf(false) }
    var showAddMusic by remember { mutableStateOf(false) }
    var viewingMedia by remember { mutableStateOf<VaultItem?>(null) }
    var playingAudio by remember { mutableStateOf<VaultItem?>(null) }
    val scope = rememberCoroutineScope()

    var pendingAfterDelete by remember { mutableStateOf<(() -> Unit)?>(null) }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingAfterDelete?.invoke()
        } else {
            Toast.makeText(context, "Could not remove original", Toast.LENGTH_SHORT).show()
        }
        pendingAfterDelete = null
    }

    fun refresh() { items = store.items() }

    fun requestDeleteOriginals(uris: List<Uri>, after: () -> Unit) {
        if (uris.isEmpty()) { after(); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pi = MediaStore.createDeleteRequest(context.contentResolver, uris)
            pendingAfterDelete = after
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else {
            uris.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
            after()
        }
    }

    LaunchedEffect(unlocked, pinSet) {
        if (!unlocked && pinSet && activity != null && store.biometricEnabled() && VaultAuth.canUseBiometric(context)) {
            VaultAuth.promptBiometric(activity, onSuccess = { unlocked = true }, onError = { })
        }
    }

    BackHandler {
        when {
            viewingMedia != null -> viewingMedia = null
            playingAudio != null -> playingAudio = null
            showAddMedia -> showAddMedia = false
            showAddMusic -> showAddMusic = false
            else -> onClose()
        }
    }

    Box(Modifier.fillMaxSize()) {
        VoidBackground(Modifier.fillMaxSize())

        if (!unlocked) {
            VaultLock(
                pinSet = pinSet,
                pinInput = pinInput,
                confirmPin = confirmPin,
                error = error,
                canBio = activity != null && VaultAuth.canUseBiometric(context),
                onDigit = { d ->
                    if (pinInput.length < 6) {
                        pinInput += d
                        error = null
                        if (pinInput.length == 6) {
                            if (!pinSet) {
                                if (confirmPin == null) {
                                    confirmPin = pinInput
                                    pinInput = ""
                                    error = "Confirm passcode"
                                } else if (confirmPin == pinInput) {
                                    store.setPin(pinInput)
                                    pinSet = true
                                    unlocked = true
                                    pinInput = ""
                                    confirmPin = null
                                    error = null
                                } else {
                                    error = "Passcodes did not match"
                                    pinInput = ""
                                    confirmPin = null
                                }
                            } else {
                                if (store.verifyPin(pinInput)) {
                                    unlocked = true
                                    pinInput = ""
                                    error = null
                                } else {
                                    error = "Wrong passcode"
                                    pinInput = ""
                                }
                            }
                        }
                    }
                },
                onBackspace = { if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1) },
                onBio = { if (activity != null) VaultAuth.promptBiometric(activity, onSuccess = { unlocked = true }, onError = { }) },
                onClose = onClose
            )
            return@Box
        }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color(0xFFE8EAF2)) }
                Column(Modifier.weight(1f)) {
                    Text("Private", color = Color(0xFFF2F4FF), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Your hidden space", color = Color(0x99C9D1E6), fontSize = 12.sp)
                }
                IconButton(onClick = { if (tab == VaultTab.MEDIA) showAddMedia = true else showAddMusic = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add", tint = Color(0xFFB9A7FF))
                }
            }

            Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VaultTab.values().forEach { t ->
                    val selected = t == tab
                    GlassSurface(
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { tab = t },
                        shape = RoundedCornerShape(16.dp),
                        strong = selected,
                        tint = if (selected) Color(0xFFB9A7FF) else Color.White
                    ) {
                        Box(Modifier.background(if (selected) Color(0x33B9A7FF) else Color.Transparent).padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Text(if (t == VaultTab.MEDIA) "Media" else "Music", color = if (selected) Color(0xFFE7DDFF) else Color(0xAAB8C1D9), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            val mediaItems = items.filter { it.type == VaultMediaType.IMAGE || it.type == VaultMediaType.VIDEO }
            val audioItems = items.filter { it.type == VaultMediaType.AUDIO }

            when (tab) {
                VaultTab.MEDIA -> {
                    if (mediaItems.isEmpty()) VaultEmpty("No hidden media", "Tap + to add photos or videos.")
                    else LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(mediaItems, key = { it.id }) { item ->
                            Box(Modifier.aspectRatio(1f).background(Color(0xFF10131D)).clickable { viewingMedia = item }) {
                                AsyncImage(model = ImageRequest.Builder(context).data(item.uri(context)).crossfade(true).build(), contentDescription = item.displayName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                if (item.type == VaultMediaType.VIDEO) {
                                    Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
                VaultTab.MUSIC -> {
                    if (audioItems.isEmpty()) VaultEmpty("No hidden music", "Tap + to add songs.")
                    else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(audioItems, key = { it.id }) { item ->
                            GlassSurface(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { playingAudio = item }, shape = RoundedCornerShape(18.dp), tint = Color(0xFFB9A7FF)) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x33B9A7FF)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFD8CCFF)) }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item.displayName, color = Color(0xFFF2F4FF), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(formatMs(item.durationMs), color = Color(0x99C9D1E6), fontSize = 12.sp)
                                    }
                                    IconButton(onClick = { scope.launch { val ok = withContext(Dispatchers.IO) { VaultManager.restore(context, item, store) }; refresh(); Toast.makeText(context, if (ok) "Restored" else "Could not restore", Toast.LENGTH_SHORT).show() } }) { Icon(Icons.Rounded.Unarchive, contentDescription = "Restore", tint = Color(0xFFB9A7FF)) }
                                    IconButton(onClick = { scope.launch(Dispatchers.IO) { VaultManager.deleteForever(context, item, store); withContext(Dispatchers.Main) { refresh() } } }) { Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFFF8A9E)) }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
            }
        }

        viewingMedia?.let { item ->
            VaultMediaViewer(item = item, onClose = { viewingMedia = null }, onRestore = {
                scope.launch { val ok = withContext(Dispatchers.IO) { VaultManager.restore(context, item, store) }; refresh(); viewingMedia = null; Toast.makeText(context, if (ok) "Restored" else "Could not restore", Toast.LENGTH_SHORT).show() }
            }, onDelete = {
                scope.launch(Dispatchers.IO) { VaultManager.deleteForever(context, item, store); withContext(Dispatchers.Main) { refresh(); viewingMedia = null } }
            })
        }
        playingAudio?.let { item -> VaultAudioPlayer(item = item, onClose = { playingAudio = null }) }

        if (showAddMedia) {
            AddMediaToVault(onClose = { showAddMedia = false }, onHide = { selected ->
                showAddMedia = false
                scope.launch {
                    val copied = mutableListOf<Pair<MediaItem, VaultItem>>()
                    withContext(Dispatchers.IO) { selected.forEach { media -> VaultManager.hideMedia(context, media, store)?.let { copied.add(media to it) } } }
                    refresh()
                    val uris = copied.map { it.first.uri }
                    requestDeleteOriginals(uris) { scope.launch { refresh() } }
                    Toast.makeText(context, "Added to private space", Toast.LENGTH_SHORT).show()
                }
            })
        }
        if (showAddMusic) {
            AddMusicToVault(onClose = { showAddMusic = false }, onHide = { selected ->
                showAddMusic = false
                scope.launch {
                    val copied = mutableListOf<Pair<Track, VaultItem>>()
                    withContext(Dispatchers.IO) { selected.forEach { track -> VaultManager.hideTrack(context, track, store)?.let { copied.add(track to it) } } }
                    refresh()
                    val uris = copied.map { it.first.contentUri }
                    requestDeleteOriginals(uris) { scope.launch { refresh() } }
                    Toast.makeText(context, "Added to private space", Toast.LENGTH_SHORT).show()
                }
            })
        }
    }
}

@Composable
private fun VaultLock(
    pinSet: Boolean,
    pinInput: String,
    confirmPin: String?,
    error: String?,
    canBio: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onBio: () -> Unit,
    onClose: () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth()) { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color(0xFFDDE2F2)) } }
            Spacer(Modifier.height(28.dp))
            Box(Modifier.size(86.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x55B9A7FF), Color(0x11000000)))), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Lock, null, tint = Color(0xFFE7DDFF), modifier = Modifier.size(34.dp)) }
            Spacer(Modifier.height(18.dp))
            Text(if (!pinSet) (if (confirmPin == null) "Set passcode" else "Confirm passcode") else "Enter passcode", color = Color(0xFFF2F4FF), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("6-digit passcode", color = Color(0x99C9D1E6), fontSize = 13.sp)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(6) { i -> val filled = i < pinInput.length; Box(Modifier.size(14.dp).clip(CircleShape).background(if (filled) Color(0xFFB9A7FF) else Color(0x33FFFFFF))) } }
            if (error != null) { Spacer(Modifier.height(14.dp)); Text(error, color = Color(0xFFFFA9B8), fontSize = 13.sp) }
            Spacer(Modifier.height(28.dp))
            val keys = listOf(listOf("1","2","3"), listOf("4","5","6"), listOf("7","8","9"), listOf("bio","0","del"))
            keys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    row.forEach { key ->
                        when (key) {
                            "bio" -> Box(Modifier.size(72.dp).clip(CircleShape).clickable(enabled = canBio && pinSet) { onBio() }, contentAlignment = Alignment.Center) { if (canBio && pinSet) Icon(Icons.Rounded.Fingerprint, null, tint = Color(0xFFB9A7FF), modifier = Modifier.size(28.dp)) }
                            "del" -> Box(Modifier.size(72.dp).clip(CircleShape).clickable { onBackspace() }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Backspace, null, tint = Color(0xFFDDE2F2)) }
                            else -> GlassSurface(modifier = Modifier.size(72.dp).clip(CircleShape).clickable { onDigit(key) }, shape = CircleShape, tint = Color(0xFFB9A7FF)) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(key, color = Color(0xFFF2F4FF), fontSize = 24.sp, fontWeight = FontWeight.Medium) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultEmpty(title: String, subtitle: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(Icons.Rounded.Lock, null, tint = Color(0x66C9D1E6), modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(title, color = Color(0xFFF2F4FF), fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = Color(0x99C9D1E6), fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

private fun formatMs(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return "%d:%02d".format(m, s)
}
