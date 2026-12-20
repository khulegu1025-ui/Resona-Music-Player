package com.example.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.ResonaApplication
import com.example.data.local.WidgetSnapshot
import com.example.widget.WidgetStateUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ResonaPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var btMonitor: BluetoothAudioMonitor
    private var pausedByBluetoothDisconnect = false

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = application as ResonaApplication

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Low-latency buffer tuning for responsive offline & direct stream playback
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                10_000,
                30_000,
                500,
                1_200,
            )
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(loadControl)
            .build()

        activePlayer = exoPlayer

        // Attach hardware AudioFX Equalizer / BassBoost / Virtualizer to active audio session
        if (exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            app.audioEffectsEngine.attachToSession(exoPlayer.audioSessionId)
        }

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    app.audioEffectsEngine.attachToSession(audioSessionId)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) pausedByBluetoothDisconnect = false
                syncWidgetFromPlayer(exoPlayer)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncWidgetFromPlayer(exoPlayer)
            }
        })

        btMonitor = BluetoothAudioMonitor(
            context = this,
            onExternalOutputDisconnected = {
                serviceScope.launch {
                    val prefs = app.preferencesRepository.userPreferences.first()
                    if (prefs.bluetoothAutoPause && exoPlayer.isPlaying) {
                        pausedByBluetoothDisconnect = true
                        exoPlayer.pause()
                    }
                }
            },
            onExternalOutputConnected = {
                serviceScope.launch {
                    val prefs = app.preferencesRepository.userPreferences.first()
                    if (prefs.bluetoothAutoResume && pausedByBluetoothDisconnect && exoPlayer.mediaItemCount > 0) {
                        pausedByBluetoothDisconnect = false
                        exoPlayer.play()
                    }
                }
            },
        )
        btMonitor.start()

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    private fun syncWidgetFromPlayer(player: ExoPlayer) {
        val app = application as ResonaApplication
        val item = player.currentMediaItem
        val extras = item?.mediaMetadata?.extras
        val trackId = item?.mediaId?.toLongOrNull() ?: -1L
        val title = item?.mediaMetadata?.title?.toString() ?: return
        val artist = item.mediaMetadata.artist?.toString().orEmpty().ifBlank { "Resona Studio" }
        val album = item.mediaMetadata.albumTitle?.toString().orEmpty()
        val coverKey = extras?.getString(EXTRA_COVER_KEY).orEmpty().ifBlank { "amber" }
        val coverUri = extras?.getString(EXTRA_COVER_URI).orEmpty()
        val hasVideo = extras?.getBoolean(EXTRA_HAS_VIDEO, false) ?: false
        val isPlayingNow = player.isPlaying

        val snapshot = WidgetSnapshot(
            trackId = trackId,
            title = title,
            artist = artist,
            album = album,
            coverKey = coverKey,
            coverUri = coverUri,
            isPlaying = isPlayingNow,
            hasVideo = hasVideo,
        )

        serviceScope.launch(Dispatchers.IO) {
            app.preferencesRepository.saveWidgetSnapshot(snapshot)
            WidgetStateUpdater.updateAllWidgets(applicationContext)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        btMonitor.stop()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        activePlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_COVER_KEY = "resona_cover_key"
        const val EXTRA_COVER_URI = "resona_cover_uri"
        const val EXTRA_HAS_VIDEO = "resona_has_video"

        @Volatile
        var activePlayer: ExoPlayer? = null
            private set
    }
}
