package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ResonaApplication
import com.example.data.local.UserPreferences
import com.example.data.model.AudioOutputStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.EqualizerPresetEntity
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSourceType
import com.example.data.network.LyricsLookupResult
import com.example.data.network.OpenAudioAlbumResult
import com.example.data.network.OpenAudioTrack
import com.example.data.network.ParsedMediaLink
import com.example.playback.ActivePlaybackState
import com.example.playback.EqHardwareState
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    LOCAL("Local Music"),
    ALL("All Songs"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    VIDEO("Videos"),
}

enum class LibrarySortOrder(val label: String) {
    RECENT("Recently Added"),
    TITLE("Title A–Z"),
    ARTIST("Artist A–Z"),
    DURATION("Duration"),
}

sealed interface LinkParseUiState {
    data object Idle : LinkParseUiState
    data object Loading : LinkParseUiState
    data class Success(val result: ParsedMediaLink) : LinkParseUiState
    data class Error(val message: String) : LinkParseUiState
}

sealed interface OpenMusicUiState {
    data object Idle : OpenMusicUiState
    data object Loading : OpenMusicUiState
    data class Success(val query: String, val albums: List<OpenAudioAlbumResult>) : OpenMusicUiState
    data class Error(val message: String) : OpenMusicUiState
}

sealed interface OpenAlbumDetailUiState {
    data object Closed : OpenAlbumDetailUiState
    data class Loading(val album: OpenAudioAlbumResult) : OpenAlbumDetailUiState
    data class Success(val album: OpenAudioAlbumResult, val tracks: List<OpenAudioTrack>) : OpenAlbumDetailUiState
    data class Error(val album: OpenAudioAlbumResult, val message: String) : OpenAlbumDetailUiState
}

sealed interface LyricsSearchUiState {
    data object Idle : LyricsSearchUiState
    data object Loading : LyricsSearchUiState
    data class Success(val query: String, val results: List<LyricsLookupResult>) : LyricsSearchUiState
    data class Error(val message: String) : LyricsSearchUiState
}

class ResonaMainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ResonaApplication
    private val musicRepo = app.musicRepository
    private val eqRepo = app.equalizerRepository
    private val prefsRepo = app.preferencesRepository
    private val playback = app.playbackController
    private val eqEngine = app.audioEffectsEngine
    private val importer = app.localMediaImporter
    private val deviceScanner = app.deviceAudioScanner
    private val parser = app.oEmbedParserService
    private val openMusic = app.openMusicDiscoveryService
    private val lyricsLookup = app.lyricsLookupService
    private val downloader = app.mediaDownloadManager

    val allTracks: StateFlow<List<TrackEntity>> = musicRepo.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed: StateFlow<List<TrackEntity>> = musicRepo.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylists: StateFlow<List<PlaylistEntity>> = musicRepo.allPlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylistRefs: StateFlow<List<PlaylistTrackCrossRef>> = musicRepo.allPlaylistRefs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allDownloads: StateFlow<List<DownloadTaskEntity>> = musicRepo.allDownloads
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val eqPresets: StateFlow<List<EqualizerPresetEntity>> = eqRepo.allPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val userPreferences: StateFlow<UserPreferences> = prefsRepo.userPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val playbackState: StateFlow<ActivePlaybackState> = playback.state
    val eqHardwareState: StateFlow<EqHardwareState> = eqEngine.state
    val audioOutputStatus: StateFlow<AudioOutputStatus> = app.bluetoothAudioMonitor.outputStatus

    val currentTrack: StateFlow<TrackEntity?> = combine(allTracks, playbackState) { tracks, pb ->
        tracks.firstOrNull { it.id == pb.currentTrackId }
            ?: tracks.firstOrNull { it.isPlayableOffline }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _selectedMoodFilter = MutableStateFlow("All")
    val selectedMoodFilter: StateFlow<String> = _selectedMoodFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _linkParseState = MutableStateFlow<LinkParseUiState>(LinkParseUiState.Idle)
    val linkParseState: StateFlow<LinkParseUiState> = _linkParseState.asStateFlow()

    private val _openMusicState = MutableStateFlow<OpenMusicUiState>(OpenMusicUiState.Idle)
    val openMusicState: StateFlow<OpenMusicUiState> = _openMusicState.asStateFlow()

    private val _openAlbumDetailState = MutableStateFlow<OpenAlbumDetailUiState>(OpenAlbumDetailUiState.Closed)
    val openAlbumDetailState: StateFlow<OpenAlbumDetailUiState> = _openAlbumDetailState.asStateFlow()

    private val _preferLossless = MutableStateFlow(true)
    val preferLossless: StateFlow<Boolean> = _preferLossless.asStateFlow()

    private val _autoFetchLyricsOnDownload = MutableStateFlow(true)
    val autoFetchLyricsOnDownload: StateFlow<Boolean> = _autoFetchLyricsOnDownload.asStateFlow()

    private val _isFetchingLyrics = MutableStateFlow(false)
    val isFetchingLyrics: StateFlow<Boolean> = _isFetchingLyrics.asStateFlow()

    private val _lyricsSearchState = MutableStateFlow<LyricsSearchUiState>(LyricsSearchUiState.Idle)
    val lyricsSearchState: StateFlow<LyricsSearchUiState> = _lyricsSearchState.asStateFlow()

    private val _nowPlayingExpanded = MutableStateFlow(false)
    val nowPlayingExpanded: StateFlow<Boolean> = _nowPlayingExpanded.asStateFlow()

    private val _openTrackInfoId = MutableStateFlow<Long?>(null)
    val openTrackInfoId: StateFlow<Long?> = _openTrackInfoId.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(
        com.example.data.importmedia.AudioPermissionHelper.hasAudioPermission(app)
    )
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _isScanningDevice = MutableStateFlow(false)
    val isScanningDevice: StateFlow<Boolean> = _isScanningDevice.asStateFlow()

    private val _lastScanSummary = MutableStateFlow<String?>(null)
    val lastScanSummary: StateFlow<String?> = _lastScanSummary.asStateFlow()

    private val _sleepTimerSecondsLeft = MutableStateFlow(0)
    val sleepTimerSecondsLeft: StateFlow<Int> = _sleepTimerSecondsLeft.asStateFlow()
    private var sleepTimerJob: kotlinx.coroutines.Job? = null

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    init {
        playback.connect()
        viewModelScope.launch {
            playbackState.collect { pb ->
                if (pb.errorMessage != null) {
                    _snackbarEvents.tryEmit(pb.errorMessage)
                    playback.clearError()
                }
            }
        }
        // Automatically detect songs on the phone if permission was already granted
        if (_hasAudioPermission.value) {
            scanDeviceMusic(silentIfNoneNew = true)
        }
    }

    fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun setNowPlayingExpanded(expanded: Boolean) {
        _nowPlayingExpanded.value = expanded
    }

    fun setOpenTrackInfo(trackId: Long?) {
        _openTrackInfoId.value = trackId
    }

    fun setMoodFilter(mood: String) {
        _selectedMoodFilter.value = mood
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun playTrack(track: TrackEntity, fromList: List<TrackEntity> = allTracks.value, startVideo: Boolean = false) {
        if (!track.isPlayableOffline) {
            _snackbarEvents.tryEmit("Attach a local MP3/MP4 to play this saved link bookmark offline.")
            return
        }
        val playableList = fromList.filter { it.isPlayableOffline }
        val index = playableList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playback.playQueue(playableList, index, autoPlay = true, startVideo = startVideo)
    }

    fun playAll(tracks: List<TrackEntity>, shuffle: Boolean = false) {
        val playable = tracks.filter { it.isPlayableOffline }
        if (playable.isEmpty()) {
            _snackbarEvents.tryEmit("No playable offline tracks in this list yet.")
            return
        }
        val ordered = if (shuffle) playable.shuffled() else playable
        playback.playQueue(ordered, 0, autoPlay = true)
    }

    fun togglePlayPause() {
        val pb = playbackState.value
        if (pb.currentTrackId == null) {
            val first = allTracks.value.firstOrNull { it.isPlayableOffline } ?: return
            playTrack(first, allTracks.value)
        } else {
            playback.togglePlayPause()
        }
    }

    fun seekTo(positionMs: Long) = playback.seekTo(positionMs)
    fun skipNext() = playback.skipNext()
    fun skipPrevious() = playback.skipPrevious()
    fun toggleVideoMode(track: TrackEntity, enableVideo: Boolean) = playback.toggleVideoMode(track, enableVideo)

    fun toggleShuffle() {
        playback.toggleShuffle()
        viewModelScope.launch {
            prefsRepo.setShuffle(!userPreferences.value.shuffleEnabled)
        }
    }

    fun cycleRepeatMode() {
        playback.cycleRepeatMode()
        viewModelScope.launch {
            val next = when (playbackState.value.repeatMode) {
                com.example.data.model.RepeatModeState.OFF -> com.example.data.model.RepeatModeState.ALL
                com.example.data.model.RepeatModeState.ALL -> com.example.data.model.RepeatModeState.ONE
                com.example.data.model.RepeatModeState.ONE -> com.example.data.model.RepeatModeState.OFF
            }
            prefsRepo.setRepeatMode(next)
        }
    }

    fun playNextInQueue(track: TrackEntity) {
        playback.playNextInQueue(track)
        _snackbarEvents.tryEmit("Added \"${track.title}\" to play next")
    }

    fun jumpToQueueIndex(index: Int) = playback.jumpToQueueIndex(index)
    fun removeFromQueue(index: Int) = playback.removeFromQueue(index)

    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch {
            musicRepo.toggleFavorite(track)
        }
    }

    fun deleteTrack(track: TrackEntity) {
        viewModelScope.launch {
            musicRepo.deleteTrack(track)
            _snackbarEvents.tryEmit("Removed \"${track.title}\" from library")
        }
    }

    fun updateTrackMetadata(track: TrackEntity, title: String, artist: String, album: String, lyricsLrc: String, moodTag: String) {
        viewModelScope.launch {
            musicRepo.updateTrack(
                track.copy(
                    title = title.trim().ifBlank { track.title },
                    artist = artist.trim().ifBlank { track.artist },
                    album = album.trim().ifBlank { track.album },
                    lyricsLrc = lyricsLrc.trim(),
                    moodTag = moodTag.trim().ifBlank { track.moodTag },
                )
            )
            _snackbarEvents.tryEmit("Updated \"${title.trim().ifBlank { track.title }}\"")
        }
    }

    fun refreshAudioPermissionState(scanIfGranted: Boolean = true) {
        val granted = com.example.data.importmedia.AudioPermissionHelper.hasAudioPermission(app)
        _hasAudioPermission.value = granted
        if (granted && scanIfGranted) {
            scanDeviceMusic(silentIfNoneNew = false)
        }
    }

    fun scanDeviceMusic(
        includeShortClips: Boolean = false,
        silentIfNoneNew: Boolean = false,
    ) {
        if (_isScanningDevice.value) return
        val granted = com.example.data.importmedia.AudioPermissionHelper.hasAudioPermission(app)
        _hasAudioPermission.value = granted
        if (!granted) {
            _lastScanSummary.value = "Audio permission needed to detect songs on your phone."
            return
        }

        viewModelScope.launch {
            _isScanningDevice.value = true
            deviceScanner.scanAllDeviceAudio(includeShortClips = includeShortClips)
                .onSuccess { detected ->
                    val existingUris = musicRepo.getAllAudioUris().toHashSet()
                    val newTracks = detected.filter { it.audioUri !in existingUris }
                    if (newTracks.isNotEmpty()) {
                        musicRepo.addTracks(newTracks)
                    }
                    val summary = when {
                        detected.isEmpty() -> "No audio files found on phone storage yet."
                        newTracks.isNotEmpty() -> "Detected ${newTracks.size} new song(s) (${detected.size} total on phone)."
                        else -> "Library up to date (${detected.size} song(s) on phone)."
                    }
                    _lastScanSummary.value = summary
                    if (!silentIfNoneNew || newTracks.isNotEmpty()) {
                        _snackbarEvents.tryEmit(summary)
                    }
                }
                .onFailure { err ->
                    val msg = "Scan failed: ${err.localizedMessage ?: "Permission denied"}"
                    _lastScanSummary.value = msg
                    if (!silentIfNoneNew) _snackbarEvents.tryEmit(msg)
                }
            _isScanningDevice.value = false
        }
    }

    fun importLocalFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            var lastInserted: TrackEntity? = null
            uris.forEach { uri ->
                val result = importer.importAudioUri(uri)
                result.onSuccess { track ->
                    val id = musicRepo.addTrack(track)
                    lastInserted = track.copy(id = id)
                    count++
                }.onFailure { err ->
                    _snackbarEvents.tryEmit("Import failed: ${err.localizedMessage ?: "Unsupported file"}")
                }
            }
            if (count > 0) {
                _snackbarEvents.tryEmit(
                    if (count == 1) "Imported \"${lastInserted?.title}\"" else "Imported $count media files offline"
                )
            }
        }
    }

    fun attachCoverArt(track: TrackEntity, imageUri: Uri) {
        viewModelScope.launch {
            importer.copyCoverImageToPrivateStorage(imageUri)
                .onSuccess { savedUri ->
                    musicRepo.updateTrack(track.copy(coverUri = savedUri))
                    _snackbarEvents.tryEmit("Updated cover art for \"${track.title}\"")
                }
                .onFailure {
                    _snackbarEvents.tryEmit("Could not attach cover image")
                }
        }
    }

    fun attachCompanionVideo(track: TrackEntity, videoUri: Uri) {
        viewModelScope.launch {
            importer.persistReadPermission(videoUri)
            musicRepo.updateTrack(
                track.copy(
                    videoUri = videoUri.toString(),
                    formatBadge = if (track.formatBadge.contains("MP4")) track.formatBadge else "${track.formatBadge} + MP4",
                )
            )
            _snackbarEvents.tryEmit("Linked companion MP4 video to \"${track.title}\"")
        }
    }

    fun attachAudioToBookmark(track: TrackEntity, audioUri: Uri) {
        viewModelScope.launch {
            importer.importAudioUri(audioUri)
                .onSuccess { imported ->
                    musicRepo.updateTrack(
                        track.copy(
                            audioUri = imported.audioUri,
                            videoUri = imported.videoUri ?: track.videoUri,
                            durationMs = imported.durationMs,
                            formatBadge = imported.formatBadge,
                            bitrateKbps = imported.bitrateKbps,
                            sourceType = TrackSourceType.LOCAL_IMPORT.name,
                        )
                    )
                    _snackbarEvents.tryEmit("Offline file attached to \"${track.title}\"")
                }
                .onFailure {
                    _snackbarEvents.tryEmit("Could not attach audio file")
                }
        }
    }

    fun importLrcForTrack(track: TrackEntity, lrcUri: Uri) {
        viewModelScope.launch {
            importer.readTextFromUri(lrcUri)
                .onSuccess { text ->
                    musicRepo.updateTrack(track.copy(lyricsLrc = text.trim()))
                    _snackbarEvents.tryEmit("Loaded synced lyrics for \"${track.title}\"")
                }
                .onFailure {
                    _snackbarEvents.tryEmit("Could not read lyrics file")
                }
        }
    }

    // Playlists
    fun createPlaylist(name: String, description: String) {
        if (name.isBlank()) return
        val keys = listOf("amber", "midnight", "analog", "horizon")
        viewModelScope.launch {
            musicRepo.createPlaylist(name, description, keys[name.length % keys.size])
            _snackbarEvents.tryEmit("Created playlist \"$name\"")
        }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch {
            musicRepo.deletePlaylist(playlist)
            _snackbarEvents.tryEmit("Deleted playlist \"${playlist.name}\"")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long, playlistName: String) {
        viewModelScope.launch {
            musicRepo.addTrackToPlaylist(playlistId, trackId)
            _snackbarEvents.tryEmit("Added to $playlistName")
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            musicRepo.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    // Link parsing & compliant downloading
    fun parseMediaLink(rawUrl: String) {
        viewModelScope.launch {
            _linkParseState.value = LinkParseUiState.Loading
            parser.parseUrl(rawUrl)
                .onSuccess { _linkParseState.value = LinkParseUiState.Success(it) }
                .onFailure { _linkParseState.value = LinkParseUiState.Error(it.message ?: "Could not parse link") }
        }
    }

    fun clearLinkParseState() {
        _linkParseState.value = LinkParseUiState.Idle
    }

    fun saveBookmarkFromLink(parsed: ParsedMediaLink) {
        viewModelScope.launch {
            musicRepo.addTrack(
                TrackEntity(
                    title = parsed.title,
                    artist = parsed.artist,
                    album = parsed.album,
                    durationMs = 0L,
                    audioUri = "",
                    coverUri = parsed.thumbnailUrl,
                    coverKey = "midnight",
                    sourceType = TrackSourceType.LINK_BOOKMARK.name,
                    sourceUrl = parsed.originalUrl,
                    formatBadge = "LINK",
                    bitrateKbps = 0,
                    moodTag = "Link Saved",
                )
            )
            _snackbarEvents.tryEmit("Saved \"${parsed.title}\" metadata card to Library")
        }
    }

    fun downloadDirectMedia(parsed: ParsedMediaLink, requestedFormat: String) {
        if (!parsed.isDirectDownloadable) {
            _snackbarEvents.tryEmit("Platform DRM streams cannot be downloaded directly. Save as a card or use Open Audio / M3U / RSS / direct URLs.")
            return
        }
        val withLyrics = _autoFetchLyricsOnDownload.value
        if (parsed.batchItems.isNotEmpty()) {
            viewModelScope.launch {
                val plId = musicRepo.createPlaylist(
                    name = parsed.title.take(40),
                    description = "Batch download (${parsed.batchItems.size} tracks)",
                    coverKey = "analog",
                )
                downloader.enqueueBatchDownload(
                    items = parsed.batchItems,
                    preferredFormat = requestedFormat,
                    autoFetchLyrics = withLyrics,
                    onTrackSaved = { _, saved ->
                        viewModelScope.launch {
                            musicRepo.addTrackToPlaylist(plId, saved.id)
                        }
                    },
                ) { done, total ->
                    if (done == total) {
                        _snackbarEvents.tryEmit("Batch complete: $total track(s) added in order to \"${parsed.title.take(32)}\"")
                    }
                }
                _snackbarEvents.tryEmit("Downloading ${parsed.batchItems.size} track(s) in order${if (withLyrics) " + lyrics" else ""}")
            }
        } else {
            downloader.enqueueDownload(parsed, requestedFormat, autoFetchLyrics = withLyrics) { result ->
                result.onSuccess { track ->
                    val lyricsNote = if (track.lyricsLrc.isNotBlank()) " + lyrics" else ""
                    _snackbarEvents.tryEmit("Downloaded \"${track.title}\" (${track.formatBadge}$lyricsNote)")
                }.onFailure { err ->
                    _snackbarEvents.tryEmit("Download failed: ${err.localizedMessage ?: "Network error"}")
                }
            }
            _snackbarEvents.tryEmit("Started ${requestedFormat.uppercase()} download: ${parsed.title}")
        }
    }

    // Open-access / Creative Commons music discovery (Internet Archive)
    fun setPreferLossless(prefer: Boolean) {
        _preferLossless.value = prefer
        val current = _openAlbumDetailState.value
        if (current is OpenAlbumDetailUiState.Success) {
            selectOpenAlbum(current.album, prefer)
        }
    }

    fun setAutoFetchLyricsOnDownload(enabled: Boolean) {
        _autoFetchLyricsOnDownload.value = enabled
    }

    fun searchOpenMusic(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _openMusicState.value = OpenMusicUiState.Error("Enter an artist, genre, or album name to search.")
            return
        }
        viewModelScope.launch {
            _openAlbumDetailState.value = OpenAlbumDetailUiState.Closed
            _openMusicState.value = OpenMusicUiState.Loading
            openMusic.searchOpenMusic(trimmed)
                .onSuccess { albums ->
                    if (albums.isEmpty()) {
                        _openMusicState.value = OpenMusicUiState.Error("No open-access music matched \"$trimmed\". Try a genre like jazz, lofi, ambient, piano, or synthwave.")
                    } else {
                        _openMusicState.value = OpenMusicUiState.Success(trimmed, albums)
                    }
                }
                .onFailure { err ->
                    _openMusicState.value = OpenMusicUiState.Error(err.localizedMessage ?: "Search failed. Check your connection.")
                }
        }
    }

    fun selectOpenAlbum(album: OpenAudioAlbumResult, preferLossless: Boolean = _preferLossless.value) {
        viewModelScope.launch {
            _openAlbumDetailState.value = OpenAlbumDetailUiState.Loading(album)
            openMusic.fetchAlbumTracks(album, preferLossless = preferLossless)
                .onSuccess { tracks ->
                    _openAlbumDetailState.value = OpenAlbumDetailUiState.Success(album, tracks)
                }
                .onFailure { err ->
                    _openAlbumDetailState.value = OpenAlbumDetailUiState.Error(album, err.localizedMessage ?: "Could not load tracks.")
                }
        }
    }

    fun closeOpenAlbum() {
        _openAlbumDetailState.value = OpenAlbumDetailUiState.Closed
    }

    fun downloadSingleOpenTrack(track: OpenAudioTrack) {
        val withLyrics = _autoFetchLyricsOnDownload.value
        downloader.enqueueDownload(track.toParsedMediaLink(), track.format, autoFetchLyrics = withLyrics) { res ->
            res.onSuccess { saved ->
                val lyricsNote = if (saved.lyricsLrc.isNotBlank()) " + lyrics" else ""
                _snackbarEvents.tryEmit("Downloaded \"${saved.title}\" (${saved.formatBadge}$lyricsNote)")
            }.onFailure { err ->
                _snackbarEvents.tryEmit("Download failed: ${err.localizedMessage ?: "Network error"}")
            }
        }
        _snackbarEvents.tryEmit("Queued \"${track.title}\" (${track.format})")
    }

    fun downloadOpenAlbumInOrder(album: OpenAudioAlbumResult, tracks: List<OpenAudioTrack>) {
        if (tracks.isEmpty()) return
        val withLyrics = _autoFetchLyricsOnDownload.value
        val parsedItems = tracks.map { it.toParsedMediaLink() }
        viewModelScope.launch {
            val plId = musicRepo.createPlaylist(
                name = album.title.take(40),
                description = "${album.artist} · ${tracks.size} tracks (${album.licenseLabel})",
                coverKey = "amber",
            )
            downloader.enqueueBatchDownload(
                items = parsedItems,
                preferredFormat = if (_preferLossless.value) "FLAC" else "MP3",
                autoFetchLyrics = withLyrics,
                onTrackSaved = { _, saved ->
                    viewModelScope.launch {
                        musicRepo.addTrackToPlaylist(plId, saved.id)
                    }
                },
            ) { done, total ->
                if (done == total) {
                    _snackbarEvents.tryEmit("Finished! $total song(s) saved in order to playlist \"${album.title.take(30)}\"")
                }
            }
            _snackbarEvents.tryEmit("Downloading ${tracks.size} song(s) in order${if (withLyrics) " + auto-lyrics" else ""}…")
        }
    }

    // One-tap synced lyrics auto-fetch via LRCLIB for any track in Library
    fun fetchLyricsForTrack(track: TrackEntity) {
        if (_isFetchingLyrics.value) return
        viewModelScope.launch {
            _isFetchingLyrics.value = true
            lyricsLookup.fetchLyrics(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
            ).onSuccess { result ->
                val text = result.bestText
                when {
                    text != null -> {
                        musicRepo.updateTrack(track.copy(lyricsLrc = text))
                        _snackbarEvents.tryEmit(
                            if (result.isSynced) "Fetched synced lyrics for \"${track.title}\""
                            else "Fetched plain lyrics for \"${track.title}\""
                        )
                    }
                    result.isInstrumental -> {
                        _snackbarEvents.tryEmit("\"${track.title}\" is listed as instrumental.")
                    }
                    else -> {
                        _snackbarEvents.tryEmit("No lyrics available for \"${track.title}\" yet.")
                    }
                }
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Could not find lyrics for \"${track.title}\"")
            }
            _isFetchingLyrics.value = false
        }
    }

    fun searchLyricsOnline(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _lyricsSearchState.value = LyricsSearchUiState.Error("Enter a song title, artist, or lyric line to search.")
            return
        }
        viewModelScope.launch {
            _lyricsSearchState.value = LyricsSearchUiState.Loading
            lyricsLookup.searchLyricsList(trimmed)
                .onSuccess { results ->
                    if (results.isEmpty()) {
                        _lyricsSearchState.value = LyricsSearchUiState.Error("No lyrics found for \"$trimmed\". Try a shorter title or artist name.")
                    } else {
                        _lyricsSearchState.value = LyricsSearchUiState.Success(trimmed, results)
                    }
                }
                .onFailure { err ->
                    _lyricsSearchState.value = LyricsSearchUiState.Error(err.localizedMessage ?: "Lyrics search failed.")
                }
        }
    }

    fun clearLyricsSearch() {
        _lyricsSearchState.value = LyricsSearchUiState.Idle
    }

    fun applyLyricsToTrack(track: TrackEntity, lyricsResult: LyricsLookupResult) {
        val text = lyricsResult.bestText ?: return
        viewModelScope.launch {
            musicRepo.updateTrack(track.copy(lyricsLrc = text))
            _snackbarEvents.tryEmit(
                if (lyricsResult.isSynced) "Added synced lyrics to \"${track.title}\""
                else "Added lyrics to \"${track.title}\""
            )
        }
    }

    fun cancelDownload(taskId: Long) = downloader.cancelDownload(taskId)
    fun removeDownloadTask(taskId: Long) = downloader.removeTask(taskId)

    // Multi-select batch actions for Library
    fun playSelectedTracks(tracks: List<TrackEntity>) {
        playAll(tracks, shuffle = false)
    }

    fun queueSelectedTracks(tracks: List<TrackEntity>) {
        val playable = tracks.filter { it.isPlayableOffline }
        if (playable.isEmpty()) {
            _snackbarEvents.tryEmit("None of the selected items are playable offline.")
            return
        }
        if (playbackState.value.currentTrackId == null) {
            playback.playQueue(playable, 0, autoPlay = true)
        } else {
            playback.appendQueue(playable)
        }
        _snackbarEvents.tryEmit("Added ${playable.size} song(s) to queue")
    }

    fun addSelectedToPlaylist(playlistId: Long, playlistName: String, tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            tracks.forEach { musicRepo.addTrackToPlaylist(playlistId, it.id) }
            _snackbarEvents.tryEmit("Added ${tracks.size} song(s) to $playlistName")
        }
    }

    fun favoriteSelectedTracks(tracks: List<TrackEntity>, markFavorite: Boolean = true) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            tracks.forEach { track ->
                if (track.isFavorite != markFavorite) musicRepo.toggleFavorite(track)
            }
            _snackbarEvents.tryEmit(
                if (markFavorite) "Favorited ${tracks.size} song(s)" else "Removed ${tracks.size} from favorites"
            )
        }
    }

    fun deleteSelectedTracks(tracks: List<TrackEntity>) {
        val removable = tracks.filter { it.sourceEnum != TrackSourceType.BUNDLED }
        if (removable.isEmpty()) {
            _snackbarEvents.tryEmit("Built-in studio tracks cannot be deleted.")
            return
        }
        viewModelScope.launch {
            removable.forEach { musicRepo.deleteTrack(it) }
            _snackbarEvents.tryEmit("Removed ${removable.size} song(s) from library")
        }
    }

    // Equalizer & Advanced DSP controls
    fun setEqEnabled(enabled: Boolean) {
        eqEngine.setEnabled(enabled)
        viewModelScope.launch { prefsRepo.setEqEnabled(enabled) }
    }

    fun setEqBand(index: Int, levelMb: Int) {
        eqEngine.setBandLevel(index, levelMb)
        val current = eqEngine.state.value
        viewModelScope.launch {
            prefsRepo.saveEqState("Custom", current.bandLevelsMb, current.bassBoost, current.virtualizer)
        }
    }

    fun setBassBoost(strength: Int) {
        eqEngine.setBassBoost(strength)
        val current = eqEngine.state.value
        viewModelScope.launch {
            prefsRepo.saveEqState("Custom", current.bandLevelsMb, current.bassBoost, current.virtualizer)
        }
    }

    fun setVirtualizer(strength: Int) {
        eqEngine.setVirtualizer(strength)
        val current = eqEngine.state.value
        viewModelScope.launch {
            prefsRepo.saveEqState("Custom", current.bandLevelsMb, current.bassBoost, current.virtualizer)
        }
    }

    fun setPreampGain(gainMb: Int) {
        eqEngine.setPreampGain(gainMb)
        viewModelScope.launch { prefsRepo.setPreampGain(gainMb) }
    }

    fun setReverbPreset(preset: com.example.playback.ReverbPresetOption) {
        eqEngine.setReverbPreset(preset)
        viewModelScope.launch { prefsRepo.setReverbPreset(preset) }
    }

    fun setChannelBalance(balance: Float) {
        eqEngine.setBalance(balance)
        viewModelScope.launch { prefsRepo.setChannelBalance(balance) }
    }

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        playback.setPlaybackParameters(speed, pitch)
        viewModelScope.launch { prefsRepo.setPlaybackSpeedAndPitch(speed, pitch) }
    }

    fun resetAdvancedAudio() {
        eqEngine.setPreampGain(0)
        eqEngine.setReverbPreset(com.example.playback.ReverbPresetOption.NONE)
        eqEngine.setBalance(0f)
        playback.setPlaybackParameters(1.0f, 1.0f)
        viewModelScope.launch {
            prefsRepo.setPreampGain(0)
            prefsRepo.setReverbPreset(com.example.playback.ReverbPresetOption.NONE)
            prefsRepo.setChannelBalance(0f)
            prefsRepo.setPlaybackSpeedAndPitch(1.0f, 1.0f)
        }
        _snackbarEvents.tryEmit("Reset spatial, preamp & speed to studio neutral")
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _sleepTimerSecondsLeft.value = 0
            _snackbarEvents.tryEmit("Sleep timer turned off")
            return
        }
        val totalSec = minutes * 60
        _sleepTimerSecondsLeft.value = totalSec
        _snackbarEvents.tryEmit("Sleep timer set for $minutes min")
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                kotlinx.coroutines.delay(1_000L)
                remaining--
                _sleepTimerSecondsLeft.value = remaining
            }
            playback.pausePlayback()
            _snackbarEvents.tryEmit("Sleep timer ended — playback paused")
        }
    }

    fun applyPreset(preset: EqualizerPresetEntity) {
        val bands = preset.parsedBandsMb()
        eqEngine.setAllParams(
            enabled = true,
            bandLevelsMb = bands,
            bassStrength = preset.bassBoost,
            virtualizerStrength = preset.virtualizer,
        )
        viewModelScope.launch {
            prefsRepo.setEqEnabled(true)
            prefsRepo.saveEqState(preset.name, bands, preset.bassBoost, preset.virtualizer)
        }
        _snackbarEvents.tryEmit("Applied EQ preset: ${preset.name}")
    }

    fun saveCustomPreset(name: String) {
        if (name.isBlank()) return
        val current = eqEngine.state.value
        viewModelScope.launch {
            eqRepo.saveCustomPreset(name, current.bandLevelsMb, current.bassBoost, current.virtualizer)
            prefsRepo.saveEqState(name.trim(), current.bandLevelsMb, current.bassBoost, current.virtualizer)
            _snackbarEvents.tryEmit("Saved custom preset \"${name.trim()}\"")
        }
    }

    fun deleteCustomPreset(preset: EqualizerPresetEntity) {
        viewModelScope.launch {
            eqRepo.deletePreset(preset)
            _snackbarEvents.tryEmit("Deleted preset \"${preset.name}\"")
        }
    }

    // Settings
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setBluetoothAutoPause(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBluetoothAutoPause(enabled) }
    }

    fun setBluetoothAutoResume(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBluetoothAutoResume(enabled) }
    }

    fun setSmoothTransitionsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSmoothTransitionsEnabled(enabled) }
    }

    fun setTransitionDurationMs(durationMs: Int) {
        viewModelScope.launch { prefsRepo.setTransitionDurationMs(durationMs) }
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSkipSilenceEnabled(enabled) }
    }

    fun setAutoNormalizeVolume(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoNormalizeVolume(enabled) }
    }
}
