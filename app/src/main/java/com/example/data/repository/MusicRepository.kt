package com.example.data.repository

import com.example.data.local.DownloadTaskDao
import com.example.data.local.PlaylistDao
import com.example.data.local.TrackDao
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.TrackEntity
import kotlinx.coroutines.flow.Flow

class MusicRepository(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val downloadTaskDao: DownloadTaskDao,
) {
    val allTracks: Flow<List<TrackEntity>> = trackDao.observeAllTracks()
    val favorites: Flow<List<TrackEntity>> = trackDao.observeFavorites()
    val recentlyPlayed: Flow<List<TrackEntity>> = trackDao.observeRecentlyPlayed()
    val videoTracks: Flow<List<TrackEntity>> = trackDao.observeVideoTracks()
    val allPlaylists: Flow<List<PlaylistEntity>> = playlistDao.observeAllPlaylists()
    val allPlaylistRefs: Flow<List<PlaylistTrackCrossRef>> = playlistDao.observeAllCrossRefs()
    val allDownloads: Flow<List<DownloadTaskEntity>> = downloadTaskDao.observeDownloads()

    fun observeTracksInPlaylist(playlistId: Long): Flow<List<TrackEntity>> =
        playlistDao.observeTracksForPlaylist(playlistId)

    suspend fun getTrackById(id: Long): TrackEntity? = trackDao.getTrackById(id)

    suspend fun getAllAudioUris(): List<String> = trackDao.getAllAudioUris()

    suspend fun addTrack(track: TrackEntity): Long = trackDao.insertTrack(track)

    suspend fun addTracks(tracks: List<TrackEntity>) = trackDao.insertTracks(tracks)

    suspend fun updateTrack(track: TrackEntity) = trackDao.updateTrack(track)

    suspend fun deleteTrack(track: TrackEntity) = trackDao.deleteTrack(track)

    suspend fun toggleFavorite(track: TrackEntity) =
        trackDao.setFavorite(track.id, !track.isFavorite)

    suspend fun recordPlay(trackId: Long) = trackDao.recordPlay(trackId)

    suspend fun createPlaylist(name: String, description: String, coverKey: String): Long =
        playlistDao.insertPlaylist(
            PlaylistEntity(name = name.trim(), description = description.trim(), coverKey = coverKey)
        )

    suspend fun deletePlaylist(playlist: PlaylistEntity) = playlistDao.deletePlaylist(playlist)

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        val pos = playlistDao.nextPosition(playlistId)
        playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, trackId, pos))
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) =
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
}
