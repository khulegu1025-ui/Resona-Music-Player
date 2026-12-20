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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ResonaPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var btMonitor: BluetoothAudioMonitor
    private var pausedByBluetoothDisconnect = false

    private var prefsJob: Job? = null
    private var smartAudioJob: Job? = null
    private var analyzeJob: Job? = null
    private var fadeInJob: Job? = null

    @Volatile private var smoothTransitionsEnabled = true
    @Volatile private var transitionDurationMs = 2000
    @Volatile private var skipSilenceEnabled = true
    @Volatile private var autoNormalizeVolume = true
    @Volatile private var currentTrackTailSilenceMs = 0L
    @Volatile private var currentTrackUri = ""
    @Volatile private var earlyTransitionTriggeredForUri = ""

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

        // Attach hardware AudioFX Equalizer / BassBoost / Virtualizer / LoudnessEnhancer / Reverb
        if (exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            app.audioEffectsEngine.attachToSession(exoPlayer.audioSessionId)
        }

        // React to user preference changes in real time (skip silence, transitions, loudness norm)
        prefsJob = serviceScope.launch {
            app.preferencesRepository.userPreferences.collect { prefs ->
                smoothTransitionsEnabled = prefs.smoothTransitionsEnabled
                transitionDurationMs = prefs.transitionDurationMs
                skipSilenceEnabled = prefs.skipSilenceEnabled
                val prevNorm = autoNormalizeVolume
                autoNormalizeVolume = prefs.autoNormalizeVolume

                exoPlayer.skipSilenceEnabled = prefs.skipSilenceEnabled

                if (!prefs.smoothTransitionsEnabled) {
                    fadeInJob?.cancel()
                    exoPlayer.volume = 1.0f
                }

                if (!prefs.autoNormalizeVolume) {
                    app.audioEffectsEngine.setNormalizationGain(0)
                } else if (!prevNorm && currentTrackUri.isNotBlank()) {
                    analyzeActiveTrack(exoPlayer, currentTrackUri)
                }
            }
        }

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    app.audioEffectsEngine.attachToSession(audioSessionId)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    pausedByBluetoothDisconnect = false
                    startSmartTransitionMonitor(exoPlayer)
                } else {
                    stopSmartTransitionMonitor()
                    fadeInJob?.cancel()
                    exoPlayer.volume = 1.0f
                }
                syncWidgetFromPlayer(exoPlayer)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val nextUri = mediaItem?.localConfiguration?.uri?.toString().orEmpty()
                currentTrackUri = nextUri
                currentTrackTailSilenceMs = 0L
                earlyTransitionTriggeredForUri = ""
                analyzeActiveTrack(exoPlayer, nextUri)

                if (smoothTransitionsEnabled && exoPlayer.isPlaying && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    triggerFadeIn(exoPlayer)
                } else {
                    fadeInJob?.cancel()
                    exoPlayer.volume = 1.0f
                }
                syncWidgetFromPlayer(exoPlayer)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                    fadeInJob?.cancel()
                    exoPlayer.volume = 1.0f
                    earlyTransitionTriggeredForUri = ""
                }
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

    private fun analyzeActiveTrack(player: ExoPlayer, uriString: String) {
        val app = application as ResonaApplication
        analyzeJob?.cancel()
        if (uriString.isBlank()) {
            app.audioEffectsEngine.setNormalizationGain(0)
            return
        }
        analyzeJob = serviceScope.launch {
            val profile = AudioLoudnessAnalyzer.analyze(applicationContext, uriString)
            if (currentTrackUri != uriString) return@launch
            if (profile != null) {
                currentTrackTailSilenceMs = profile.trailingSilenceMs
                if (autoNormalizeVolume) {
                    app.audioEffectsEngine.setNormalizationGain(profile.recommendedBoostMb)
                } else {
                    app.audioEffectsEngine.setNormalizationGain(0)
                }
            } else {
                currentTrackTailSilenceMs = 0L
                app.audioEffectsEngine.setNormalizationGain(0)
            }
        }
    }

    private fun triggerFadeIn(player: ExoPlayer) {
        fadeInJob?.cancel()
        val fadeMs = (transitionDurationMs / 2).coerceIn(350, 1200)
        val steps = 14
        fadeInJob = serviceScope.launch {
            player.volume = 0.2f
            for (i in 1..steps) {
                delay((fadeMs / steps).toLong())
                if (!player.isPlaying) {
                    player.volume = 1.0f
                    return@launch
                }
                val frac = i.toFloat() / steps.toFloat()
                player.volume = (0.2f + 0.8f * frac).coerceIn(0f, 1f)
            }
            player.volume = 1.0f
        }
    }

    private fun startSmartTransitionMonitor(player: ExoPlayer) {
        smartAudioJob?.cancel()
        smartAudioJob = serviceScope.launch {
            while (true) {
                if (!player.isPlaying) break
                val duration = player.duration
                val pos = player.currentPosition
                val canAdvance = player.hasNextMediaItem() || player.repeatMode == Player.REPEAT_MODE_ALL

                if (duration > 5_000L && canAdvance && player.repeatMode != Player.REPEAT_MODE_ONE) {
                    val tailCut = if (skipSilenceEnabled) currentTrackTailSilenceMs else 0L
                    val effectiveEndMs = (duration - tailCut).coerceAtLeast(3_000L)
                    val remainingMs = effectiveEndMs - pos

                    // Cut trailing dead silence and switch seamlessly to next track
                    if (skipSilenceEnabled && tailCut >= 1_200L && remainingMs <= 180L && earlyTransitionTriggeredForUri != currentTrackUri) {
                        earlyTransitionTriggeredForUri = currentTrackUri
                        if (player.hasNextMediaItem()) {
                            player.seekToNextMediaItem()
                        } else {
                            player.seekTo(0, 0L)
                        }
                        player.play()
                    } else if (smoothTransitionsEnabled && fadeInJob?.isActive != true) {
                        val fadeWindow = transitionDurationMs.toLong().coerceIn(600L, 4_500L)
                        if (remainingMs in 0L..fadeWindow) {
                            val norm = (remainingMs.toFloat() / fadeWindow.toFloat()).coerceIn(0f, 1f)
                            player.volume = (0.16f + 0.84f * norm).coerceIn(0.16f, 1f)
                        } else if (pos > 1_500L && player.volume < 0.99f) {
                            player.volume = 1.0f
                        }
                    }
                }
                delay(120L)
            }
        }
    }

    private fun stopSmartTransitionMonitor() {
        smartAudioJob?.cancel()
        smartAudioJob = null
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
        stopSmartTransitionMonitor()
        prefsJob?.cancel()
        analyzeJob?.cancel()
        fadeInJob?.cancel()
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
