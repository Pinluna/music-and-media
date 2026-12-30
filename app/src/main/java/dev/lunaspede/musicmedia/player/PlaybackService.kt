package dev.lunaspede.musicmedia.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.lunaspede.musicmedia.BuildConfig
import dev.lunaspede.musicmedia.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var fadeLoopJob: Job? = null
    private var transitionJob: Job? = null

    private val boostProcessor = BoostAudioProcessor()
    private val fadeProcessor = FadeAudioProcessor()
    private val silenceProcessor = SilenceSkippingAudioProcessor(
        /* minimumSilenceDurationUs = */ 300_000L, // 300ms of near-silence -> trim
        /* silenceRetentionRatio = */ 0.05f,       // keep only a tiny bit of longer silence
        // Must exceed minimumSilenceDurationUs / 2 for the processor's fade padding.
        /* maxSilenceToKeepDurationUs = */ 240_000L,
        /* minVolumeToKeepPercentageWhenMuting = */ 10,
        /* silenceThresholdLevel = */ 320 // ~ -40 dBFS: true silence / silent intros & outros
    ).apply { setEnabled(true) }

    @Volatile
    private var manualFadeActive = false

    override fun onCreate() {
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId("music_media_playback")
                .setChannelName(dev.lunaspede.musicmedia.R.string.app_name)
                .build()
        )
        super.onCreate()
        val boostPrefs = AudioBoostPrefs(this)
        boostProcessor.setBoostPercent(boostPrefs.boostPercent())
        silenceProcessor.setEnabled(true)
        fadeProcessor.setEnabled(true)
        instance = this

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                // 16-bit PCM keeps SilenceSkippingAudioProcessor active (it requires PCM16);
                // our boost + fade processors include float math internally for smooth gain.
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(silenceProcessor, boostProcessor, fadeProcessor))
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                Companion.audioSessionId = audioSessionId
                onAudioSessionIdChanged?.invoke(audioSessionId)
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                manualFadeActive = false
                fadeProcessor.beginFadeIn(220)
                if (BuildConfig.DEBUG) android.util.Log.d("AudioFade", "fadeIn track=$reason")
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK &&
                    oldPosition.mediaItemIndex != newPosition.mediaItemIndex
                ) {
                    manualFadeActive = false
                    fadeProcessor.beginFadeIn(220)
                }
            }
        })
        startFadeLoop(player)
        val sessionIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_NOW_PLAYING
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            1001,
            sessionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(pendingIntent)
            .build()
    }

    private fun startFadeLoop(player: Player) {
        fadeLoopJob?.cancel()
        fadeLoopJob = scope.launch {
            while (true) {
                if (!manualFadeActive) {
                    val dur = player.duration
                    val pos = player.currentPosition
                    val remaining = dur - pos
                    val target = if (player.isPlaying && dur > 3000 && remaining in 0..FADE_OUT_MS) {
                        // Equal-power curve: loud until close to the very end, then smooth trail-off.
                        sin((remaining.toFloat() / FADE_OUT_MS.toFloat()) * (Math.PI / 2).toFloat()).toFloat()
                    } else 1f
                    fadeProcessor.setTargetGain(target)
                    if (BuildConfig.DEBUG && target < 0.995f) {
                        android.util.Log.d("AudioFade", "fadeOut target=$target remaining=$remaining")
                    }
                }
                delay(40)
            }
        }
    }

    /** Fades out quickly, runs [action] (e.g. next track), then lets the new track fade in. */
    fun requestTrackChange(action: (Player) -> Unit) {
        val player = mediaSession?.player ?: return
        transitionJob?.cancel()
        manualFadeActive = true
        fadeProcessor.beginFadeOut(140)
        if (BuildConfig.DEBUG) android.util.Log.d("AudioFade", "manualFadeOut")
        transitionJob = scope.launch {
            delay(140)
            action(player)
            // Fallback in case the transition listener didn't fire (e.g. same index / seek to 0)
            delay(60)
            if (manualFadeActive) {
                manualFadeActive = false
                fadeProcessor.beginFadeIn(220)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        // Keep playing when the app is swiped away from recents (foreground service notification remains)
        val p = mediaSession?.player
        if (p?.isPlaying != true) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    fun applyBoostPercent(percent: Int) {
        val clamped = AudioBoost.clampPercent(percent)
        boostProcessor.setBoostPercent(clamped)
        AudioBoostPrefs(this).setBoostPercent(clamped)
    }

    fun currentBoostPercent(): Int = boostProcessor.boostPercent()

    override fun onDestroy() {
        fadeLoopJob?.cancel()
        transitionJob?.cancel()
        mediaSession?.run {
            player.release()
            release()
        }
        if (instance === this) instance = null
        mediaSession = null
        audioSessionId = 0
        onAudioSessionIdChanged = null
        super.onDestroy()
    }

    companion object {
        private const val FADE_OUT_MS = 380
        const val ACTION_OPEN_NOW_PLAYING = "dev.lunaspede.musicmedia.OPEN_NOW_PLAYING"
        const val EXTRA_OPEN_NOW_PLAYING = "open_now_playing"
        @Volatile
        var audioSessionId: Int = 0
        var onAudioSessionIdChanged: ((Int) -> Unit)? = null
        @Volatile
        var instance: PlaybackService? = null
    }
}
