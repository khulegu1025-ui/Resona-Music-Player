package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.EqualizerPresetEntity
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        EqualizerPresetEntity::class,
        DownloadTaskEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ResonaDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun equalizerPresetDao(): EqualizerPresetDao
    abstract fun downloadTaskDao(): DownloadTaskDao

    suspend fun ensureSeeded(context: Context) {
        withContext(Dispatchers.IO) {
            if (trackDao().countTracks() == 0) {
                val tracks = ResonaSeedData.starterTracks(context)
                val insertedIds = tracks.map { trackDao().insertTrack(it) }
                if (playlistDao().countPlaylists() == 0) {
                    val playlists = ResonaSeedData.starterPlaylists()
                    val firstPl = playlistDao().insertPlaylist(playlists[0])
                    val secondPl = playlistDao().insertPlaylist(playlists[1])
                    insertedIds.take(3).forEachIndexed { index, trackId ->
                        playlistDao().addTrackToPlaylist(PlaylistTrackCrossRef(firstPl, trackId, index))
                    }
                    insertedIds.drop(1).forEachIndexed { index, trackId ->
                        playlistDao().addTrackToPlaylist(PlaylistTrackCrossRef(secondPl, trackId, index))
                    }
                }
            }
            if (equalizerPresetDao().countPresets() == 0) {
                equalizerPresetDao().insertPresets(ResonaSeedData.builtInPresets())
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: ResonaDatabase? = null

        fun getInstance(context: Context): ResonaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResonaDatabase::class.java,
                    "resona_offline.db",
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
