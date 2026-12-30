package dev.lunaspede.musicmedia.player

import android.content.ComponentName
import android.content.Context
import android.media.audiofx.Equalizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import dev.lunaspede.musicmedia.data.MusicPrefs
import dev.lunaspede.musicmedia.data.Track
import kotlinx.coroutines.*

class PlayerController(private val context: Context) {
    private val prefs = MusicPrefs(context)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var timerJob: Job? = null
    private var equalizer: Equalizer? = null
    private var lastSessionId = -1

    var currentTrack by mutableStateOf<Track?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var progressMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var shuffleEnabled by mutableStateOf(false)
        private set
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set
    var queue by mutableStateOf<List<Track>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(-1)
        private set
    var currentSpeed by mutableStateOf(prefs.playbackSpeed())
        private set
    var sleepEndMs by mutableLongStateOf(prefs.sleepTimerEndMs())
        private set
    var equalizerOn by mutableStateOf(prefs.eqEnabled())
        private set
    var eqBands by mutableStateOf(prefs.eqBands())
        private set
    var eqPreset by mutableStateOf(prefs.eqPreset())
        private set
    var boostPercent by mutableIntStateOf(AudioBoostPrefs(context).boostPercent())
        private set

    fun connect() {
        if (controllerFuture != null) return
        PlaybackService.onAudioSessionIdChanged = { applyEqualizer() }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val c = future.get()
                controller = c
                c.addListener(listener)
                c.playbackParameters = PlaybackParameters(prefs.playbackSpeed())
                syncFromPlayer()
                startProgressLoop()
                startSleepTimerLoop()
            } catch (_: Exception) { }
        }, MoreExecutors.directExecutor())
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { syncFromPlayer() }
        override fun onPlaybackStateChanged(playbackState: Int) { syncFromPlayer() }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffleEnabled = shuffleModeEnabled }
        override fun onRepeatModeChanged(mode: Int) { repeatMode = mode }
        override fun onEvents(player: Player, events: Player.Events) { syncFromPlayer() }
    }

    private fun syncFromPlayer() {
        val c = controller ?: return
        isPlaying = c.isPlaying
        durationMs = c.duration.coerceAtLeast(0L)
        progressMs = c.currentPosition.coerceAtLeast(0L)
        shuffleEnabled = c.shuffleModeEnabled
        repeatMode = c.repeatMode
        currentIndex = c.currentMediaItemIndex

        // Restore queue after process recreation: MediaController holds the service's items,
        // but this PlayerController instance may have an empty in-memory queue.
        if (c.mediaItemCount > 0 && queue.size != c.mediaItemCount) {
            queue = (0 until c.mediaItemCount).mapNotNull { i -> c.getMediaItemAt(i).toTrack() }
        }
        val idx = c.currentMediaItemIndex
        if (idx in queue.indices) {
            val newTrack = queue[idx]
            if (currentTrack?.id != newTrack.id) {
                currentTrack = newTrack
                prefs.recordPlayed(newTrack.id)
            }
        } else if (queue.isEmpty()) {
            currentTrack = null
        }
        applyEqualizer()
    }

    private fun MediaItem.toTrack(): Track? {
        val id = mediaId.toLongOrNull() ?: return null
        val uri = localConfiguration?.uri ?: return null
        return Track(
            id = id,
            title = mediaMetadata.title?.toString() ?: "Unknown",
            artist = mediaMetadata.artist?.toString() ?: "Unknown artist",
            album = mediaMetadata.albumTitle?.toString() ?: "Unknown album",
            albumId = 0,
            durationMs = mediaMetadata.durationMs ?: 0L,
            contentUri = uri,
            albumArtUri = mediaMetadata.artworkUri,
            dateAdded = 0L,
            folderName = "Music"
        )
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                controller?.let {
                    progressMs = it.currentPosition.coerceAtLeast(0L)
                    durationMs = it.duration.coerceAtLeast(0L)
                }
                delay(250)
            }
        }
    }

    private fun startSleepTimerLoop() {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                val end = prefs.sleepTimerEndMs()
                sleepEndMs = end
                if (end > 0 && System.currentTimeMillis() >= end) {
                    controller?.pause()
                    prefs.setSleepTimerEndMs(0L)
                    sleepEndMs = 0L
                }
                delay(1500)
            }
        }
    }

    fun setSleepTimer(minutes: Int?) {
        val end = if (minutes == null) 0L else System.currentTimeMillis() + minutes * 60_000L
        prefs.setSleepTimerEndMs(end)
        sleepEndMs = end
    }

    fun setSpeed(value: Float) {
        currentSpeed = value.coerceIn(0.5f, 2.0f)
        controller?.playbackParameters = PlaybackParameters(currentSpeed)
        prefs.setPlaybackSpeed(currentSpeed)
    }

    fun updateBoostPercent(percent: Int) {
        val clamped = AudioBoost.clampPercent(percent)
        boostPercent = clamped
        PlaybackService.instance?.applyBoostPercent(clamped) ?: AudioBoostPrefs(context).setBoostPercent(clamped)
    }

    fun setEqEnabled(on: Boolean) {
        equalizerOn = on
        prefs.setEqEnabled(on)
        applyEqualizer()
    }

    fun setEqBand(index: Int, value: Int) {
        val list = eqBands.toMutableList()
        if (index in list.indices) list[index] = value.coerceIn(-100, 100)
        eqBands = list
        eqPreset = "Custom"
        prefs.setEqBands(list)
        prefs.setEqPreset(eqPreset)
        applyEqualizer()
    }

    fun setEqPreset(name: String, bands: List<Int>) {
        eqPreset = name
        eqBands = bands.take(5).padTo(5, 0)
        prefs.setEqPreset(name)
        prefs.setEqBands(eqBands)
        applyEqualizer()
    }

    private fun List<Int>.padTo(size: Int, fill: Int): List<Int> =
        if (this.size >= size) take(size) else this + List(size - this.size) { fill }

    private fun applyEqualizer() {
        val sessionId = PlaybackService.audioSessionId
        if (sessionId == 0) return
        try {
            val eq = if (equalizer != null && lastSessionId == sessionId) {
                equalizer!!
            } else {
                equalizer?.release()
                Equalizer(0, sessionId).also { equalizer = it }
            }
            lastSessionId = sessionId
            eq.enabled = equalizerOn
            val range = eq.bandLevelRange
            val min = range[0]
            val max = range[1]
            for (i in 0 until minOf(eq.numberOfBands.toInt(), eqBands.size)) {
                val pct = eqBands[i] / 100f
                eq.setBandLevel(i.toShort(), (min + (max - min) * ((pct + 1f) / 2f)).toInt().toShort())
            }
        } catch (_: Exception) { }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        queue = tracks
        currentIndex = safeIndex
        currentTrack = tracks[safeIndex]
        prefs.recordPlayed(tracks[safeIndex].id)
        val items = tracks.map { it.toMediaItem() }
        val service = PlaybackService.instance
        if (service != null) {
            service.requestTrackChange { p ->
                p.setMediaItems(items, safeIndex, 0L)
                p.prepare()
                p.play()
            }
        } else {
            c.setMediaItems(items, safeIndex, 0L)
            c.prepare()
            c.play()
        }
    }

    fun playTrack(track: Track, all: List<Track>) {
        val idx = all.indexOfFirst { it.id == track.id }.let { if (it >= 0) it else 0 }
        val list = if (all.isNotEmpty()) all else listOf(track)
        playTracks(list, idx)
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0)
            c.play()
        }
    }

    fun next() {
        val c = controller ?: return
        val service = PlaybackService.instance
        if (service != null) {
            service.requestTrackChange { p ->
                if (p.hasNextMediaItem()) p.seekToNextMediaItem() else p.seekTo(0, 0)
                p.play()
            }
        } else {
            if (c.hasNextMediaItem()) c.seekToNextMediaItem() else c.seekTo(0, 0)
        }
    }

    fun previous() {
        val c = controller ?: return
        if (c.currentPosition > 3000) { c.seekTo(0); return }
        val service = PlaybackService.instance
        if (service != null) {
            service.requestTrackChange { p ->
                if (p.hasPreviousMediaItem()) p.seekToPreviousMediaItem() else p.seekTo(0)
                p.play()
            }
        } else {
            if (c.hasPreviousMediaItem()) c.seekToPreviousMediaItem() else c.seekTo(0)
        }
    }

    fun seekTo(ms: Long) {
        val c = controller ?: return
        val dur = if (c.duration > 0) c.duration else durationMs
        // Stay clear of the very end so dragging the indicator can't trigger auto-advance.
        val safeMax = (dur - 3000L).coerceAtLeast(0L)
        c.seekTo(ms.coerceIn(0L, safeMax))
    }

    fun addToQueue(track: Track, playNext: Boolean) {
        val c = controller ?: return
        val item = track.toMediaItem()
        if (playNext) c.addMediaItem((c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount), item)
        else c.addMediaItem(item)
        syncFromPlayer()
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount && index != c.currentMediaItemIndex) {
            c.removeMediaItem(index)
            syncFromPlayer()
        }
    }

    fun seekToIndex(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekToDefaultPosition(index)
            c.play()
        }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        shuffleEnabled = c.shuffleModeEnabled
    }

    fun toggleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        repeatMode = c.repeatMode
    }

    fun release() {
        progressJob?.cancel()
        timerJob?.cancel()
        try { equalizer?.release() } catch (_: Exception) { }
        equalizer = null
        lastSessionId = -1
        if (PlaybackService.onAudioSessionIdChanged != null) PlaybackService.onAudioSessionIdChanged = null
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
    }

    private fun Track.toMediaItem(): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(albumArtUri)
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(meta)
            .build()
    }
}
