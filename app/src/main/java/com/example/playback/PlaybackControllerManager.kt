package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.model.RepeatModeState
import com.example.data.model.TrackEntity
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ActivePlaybackState(
    val currentTrackId: Long? = null,
    val queueTrackIds: List<Long> = emptyList(),
    val isPlaying: Boolean = false,
    val isVideoMode: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.ALL,
    val isBuffering: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val errorMessage: String? = null,
)

class PlaybackControllerManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(ActivePlaybackState())
    val state: StateFlow<ActivePlaybackState> = _state.asStateFlow()

    var onTrackStartedCallback: ((Long) -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.value = _state.value.copy(isPlaying = isPlaying, errorMessage = null)
            if (isPlaying) startProgressPolling() else stopProgressPolling()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val c = controller ?: return
            _state.value = _state.value.copy(
                isBuffering = playbackState == Player.STATE_BUFFERING,
                durationMs = c.duration.takeIf { it > 0L } ?: _state.value.durationMs,
                positionMs = c.currentPosition.coerceAtLeast(0L),
            )
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val c = controller ?: return
            val trackId = mediaItem?.mediaId?.toLongOrNull()
            _state.value = _state.value.copy(
                currentTrackId = trackId,
                durationMs = c.duration.takeIf { it > 0L } ?: _state.value.durationMs,
                positionMs = c.currentPosition.coerceAtLeast(0L),
                isVideoMode = mediaItem?.mediaMetadata?.extras?.getBoolean(ResonaPlaybackService.EXTRA_HAS_VIDEO, false) == true && _state.value.isVideoMode,
                errorMessage = null,
            )
            if (trackId != null) onTrackStartedCallback?.invoke(trackId)
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = "Playback issue: ${error.localizedMessage ?: "File could not be decoded"}",
            )
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.value = _state.value.copy(shuffleEnabled = shuffleModeEnabled)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val mapped = when (repeatMode) {
                Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
                Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
                else -> RepeatModeState.OFF
            }
            _state.value = _state.value.copy(repeatMode = mapped)
        }
    }

    fun connect(onReady: (() -> Unit)? = null) {
        if (controller != null) {
            onReady?.invoke()
            return
        }
        val token = SessionToken(context, ComponentName(context, ResonaPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync().also { future ->
            future.addListener({
                runCatching {
                    val mediaController = future.get()
                    controller = mediaController
                    mediaController.addListener(listener)
                    syncStateFromController(mediaController)
                    if (mediaController.isPlaying) startProgressPolling()
                    onReady?.invoke()
                }
            }, MoreExecutors.directExecutor())
        }
    }

    fun playQueue(
        tracks: List<TrackEntity>,
        startIndex: Int,
        autoPlay: Boolean = true,
        startVideo: Boolean = false,
        initialPositionMs: Long = 0L,
    ) {
        val playable = tracks.filter { it.isPlayableOffline }
        if (playable.isEmpty()) return
        val targetTrack = tracks.getOrNull(startIndex)
        val resolvedIndex = targetTrack?.let { t -> playable.indexOfFirst { it.id == t.id } }
            ?.takeIf { it >= 0 } ?: 0

        val execute = {
            val c = controller
            if (c != null) {
                val items = playable.map { track ->
                    val useVideo = startVideo && track.id == playable[resolvedIndex].id && !track.videoUri.isNullOrBlank()
                    buildMediaItem(track, preferVideo = useVideo)
                }
                c.setMediaItems(items, resolvedIndex, initialPositionMs)
                c.prepare()
                if (autoPlay) c.play()
                val current = playable[resolvedIndex]
                _state.value = _state.value.copy(
                    currentTrackId = current.id,
                    queueTrackIds = playable.map { it.id },
                    durationMs = current.durationMs,
                    positionMs = initialPositionMs,
                    isVideoMode = startVideo && current.hasVideo,
                    errorMessage = null,
                )
                if (autoPlay) onTrackStartedCallback?.invoke(current.id)
            }
        }
        if (controller != null) execute() else connect(execute)
    }

    fun toggleVideoMode(track: TrackEntity, enableVideo: Boolean) {
        val c = controller ?: return
        if (!track.hasVideo) return
        val pos = c.currentPosition.coerceAtLeast(0L)
        val wasPlaying = c.isPlaying
        val idx = c.currentMediaItemIndex
        val newItem = buildMediaItem(track, preferVideo = enableVideo)
        c.replaceMediaItem(idx, newItem)
        c.seekTo(idx, pos)
        c.prepare()
        if (wasPlaying) c.play()
        _state.value = _state.value.copy(isVideoMode = enableVideo)
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
            c.play()
        }
    }

    fun pausePlayback() {
        controller?.pause()
    }

    fun setPlaybackParameters(speed: Float, pitch: Float) {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        val safePitch = pitch.coerceIn(0.75f, 1.25f)
        controller?.playbackParameters = androidx.media3.common.PlaybackParameters(safeSpeed, safePitch)
        _state.value = _state.value.copy(
            playbackSpeed = safeSpeed,
            playbackPitch = safePitch,
        )
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        c.seekTo(positionMs.coerceAtLeast(0L))
        _state.value = _state.value.copy(positionMs = positionMs.coerceAtLeast(0L))
    }

    fun skipNext() {
        controller?.let {
            if (it.hasNextMediaItem()) it.seekToNextMediaItem() else it.seekTo(0, 0L)
            it.play()
        }
    }

    fun skipPrevious() {
        controller?.let {
            if (it.currentPosition > 3_500L) {
                it.seekTo(0L)
            } else if (it.hasPreviousMediaItem()) {
                it.seekToPreviousMediaItem()
            } else {
                it.seekTo(0L)
            }
            it.play()
        }
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setShuffleAndRepeat(shuffle: Boolean, repeat: RepeatModeState) {
        controller?.let { c ->
            c.shuffleModeEnabled = shuffle
            c.repeatMode = when (repeat) {
                RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
                RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
                RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
            }
        }
        _state.value = _state.value.copy(shuffleEnabled = shuffle, repeatMode = repeat)
    }

    fun playNextInQueue(track: TrackEntity) {
        if (!track.isPlayableOffline) return
        val c = controller ?: return
        val insertIdx = (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount)
        c.addMediaItem(insertIdx, buildMediaItem(track, preferVideo = false))
        val ids = _state.value.queueTrackIds.toMutableList()
        ids.add(insertIdx.coerceAtMost(ids.size), track.id)
        _state.value = _state.value.copy(queueTrackIds = ids)
    }

    fun appendQueue(tracks: List<TrackEntity>) {
        val playable = tracks.filter { it.isPlayableOffline }
        if (playable.isEmpty()) return
        val c = controller ?: return
        playable.forEach { t -> c.addMediaItem(buildMediaItem(t, preferVideo = false)) }
        _state.value = _state.value.copy(queueTrackIds = _state.value.queueTrackIds + playable.map { it.id })
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount && c.mediaItemCount > 1) {
            c.removeMediaItem(index)
            val ids = _state.value.queueTrackIds.toMutableList()
            if (index in ids.indices) ids.removeAt(index)
            _state.value = _state.value.copy(queueTrackIds = ids)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekTo(index, 0L)
            c.play()
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private fun buildMediaItem(track: TrackEntity, preferVideo: Boolean): MediaItem {
        val sourceUri = if (preferVideo && !track.videoUri.isNullOrBlank()) track.videoUri else track.audioUri
        val extras = Bundle().apply {
            putString(ResonaPlaybackService.EXTRA_COVER_KEY, track.coverKey)
            putString(ResonaPlaybackService.EXTRA_COVER_URI, track.coverUri.orEmpty())
            putBoolean(ResonaPlaybackService.EXTRA_HAS_VIDEO, track.hasVideo)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.coverUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(sourceUri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun syncStateFromController(c: MediaController) {
        val ids = (0 until c.mediaItemCount).mapNotNull { c.getMediaItemAt(it).mediaId.toLongOrNull() }
        val repeat = when (c.repeatMode) {
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            else -> RepeatModeState.OFF
        }
        _state.value = _state.value.copy(
            currentTrackId = c.currentMediaItem?.mediaId?.toLongOrNull(),
            queueTrackIds = ids,
            isPlaying = c.isPlaying,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it > 0L } ?: _state.value.durationMs,
            shuffleEnabled = c.shuffleModeEnabled,
            repeatMode = repeat,
        )
    }

    private fun startProgressPolling() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val c = controller ?: break
                _state.value = _state.value.copy(
                    positionMs = c.currentPosition.coerceAtLeast(0L),
                    durationMs = c.duration.takeIf { it > 0L } ?: _state.value.durationMs,
                )
                delay(250L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    fun release() {
        stopProgressPolling()
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
    }
}
