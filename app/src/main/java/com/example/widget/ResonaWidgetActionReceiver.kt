package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.ResonaApplication
import com.example.playback.ResonaPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ResonaWidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? ResonaApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            try {
                val player = ResonaPlaybackService.activePlayer
                if (player != null && player.mediaItemCount > 0) {
                    when (action) {
                        ACTION_PLAY_PAUSE -> if (player.isPlaying) player.pause() else player.play()
                        ACTION_NEXT -> {
                            if (player.hasNextMediaItem()) player.seekToNextMediaItem() else player.seekTo(0, 0L)
                            player.play()
                        }
                        ACTION_PREVIOUS -> {
                            if (player.currentPosition > 3_500L) player.seekTo(0L)
                            else if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                            else player.seekTo(0L)
                            player.play()
                        }
                    }
                } else {
                    // Cold-start playback directly from seeded/local Room library
                    val tracks = app.musicRepository.allTracks.first().filter { it.isPlayableOffline }
                    val snapshot = app.preferencesRepository.widgetSnapshot.first()
                    if (tracks.isNotEmpty()) {
                        val currentIdx = tracks.indexOfFirst { it.id == snapshot.trackId }.coerceAtLeast(0)
                        val targetIdx = when (action) {
                            ACTION_NEXT -> (currentIdx + 1) % tracks.size
                            ACTION_PREVIOUS -> if (currentIdx - 1 < 0) tracks.lastIndex else currentIdx - 1
                            else -> currentIdx
                        }
                        app.playbackController.playQueue(tracks, targetIdx, autoPlay = true)
                    }
                }
                WidgetStateUpdater.updateAllWidgets(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.widget.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.example.widget.ACTION_PREVIOUS"
    }
}
