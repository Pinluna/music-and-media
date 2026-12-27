package dev.lunaspede.musicmedia.player

import androidx.media3.common.AudioAttributes
import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.lunaspede.musicmedia.MainActivity

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private val boostProcessor = BoostAudioProcessor()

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
        instance = this

        val renderersFactory = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(boostProcessor))
                    .build()
            }
        }.setEnableAudioFloatOutput(true)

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
        })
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
        const val ACTION_OPEN_NOW_PLAYING = "dev.lunaspede.musicmedia.OPEN_NOW_PLAYING"
        const val EXTRA_OPEN_NOW_PLAYING = "open_now_playing"
        @Volatile
        var audioSessionId: Int = 0
        var onAudioSessionIdChanged: ((Int) -> Unit)? = null
        @Volatile
        var instance: PlaybackService? = null
    }
}
