package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.TrackEntity
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.NowPlayingScreen
import com.example.ui.components.TrackOptionsSheet
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ResonaTheme
import com.example.ui.viewmodel.ResonaMainViewModel

private enum class ResonaDestination(
    val route: String,
    val labelRes: Int,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    LIBRARY("library", R.string.nav_library, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    SEARCH("search", R.string.nav_search, Icons.Rounded.Search, Icons.Outlined.Search),
    EQUALIZER("equalizer", R.string.nav_equalizer, Icons.Rounded.Equalizer, Icons.Outlined.Equalizer),
}

class MainActivity : ComponentActivity() {

    private val viewModel: ResonaMainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetIntent(intent)

        setContent {
            val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
            ResonaTheme(themeMode = prefs.themeMode) {
                ResonaAppRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    private fun handleWidgetIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false) == true) {
            viewModel.setNowPlayingExpanded(true)
        }
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "resona_open_now_playing"
        const val EXTRA_TRACK_ID = "resona_track_id"
    }
}

@Composable
private fun ResonaAppRoot(viewModel: ResonaMainViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val playlists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    val playlistRefs by viewModel.allPlaylistRefs.collectAsStateWithLifecycle()
    val downloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val presets by viewModel.eqPresets.collectAsStateWithLifecycle()
    val prefs by viewModel.userPreferences.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val eqState by viewModel.eqHardwareState.collectAsStateWithLifecycle()
    val audioOutput by viewModel.audioOutputStatus.collectAsStateWithLifecycle()
    val currentTrack by viewModel.currentTrack.collectAsStateWithLifecycle()
    val selectedMood by viewModel.selectedMoodFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val linkParseState by viewModel.linkParseState.collectAsStateWithLifecycle()
    val nowPlayingExpanded by viewModel.nowPlayingExpanded.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val isScanningDevice by viewModel.isScanningDevice.collectAsStateWithLifecycle()
    val lastScanSummary by viewModel.lastScanSummary.collectAsStateWithLifecycle()
    val sleepTimerSecondsLeft by viewModel.sleepTimerSecondsLeft.collectAsStateWithLifecycle()
    val openMusicState by viewModel.openMusicState.collectAsStateWithLifecycle()
    val openAlbumDetailState by viewModel.openAlbumDetailState.collectAsStateWithLifecycle()
    val preferLossless by viewModel.preferLossless.collectAsStateWithLifecycle()
    val autoFetchLyrics by viewModel.autoFetchLyricsOnDownload.collectAsStateWithLifecycle()
    val isFetchingLyrics by viewModel.isFetchingLyrics.collectAsStateWithLifecycle()
    val lyricsSearchState by viewModel.lyricsSearchState.collectAsStateWithLifecycle()

    var currentDest by rememberSaveable { mutableStateOf(ResonaDestination.HOME) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var menuTrack by remember { mutableStateOf<TrackEntity?>(null) }

    // Runtime audio permission launcher (READ_MEDIA_AUDIO on API 33+, READ_EXTERNAL_STORAGE on API <= 32)
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshAudioPermissionState(scanIfGranted = granted)
        if (!granted) {
            viewModel.emitMessage("Audio access denied — allow it in Settings or use Pick Files.")
        }
    }

    val requestScanDeviceMusic = {
        if (com.example.data.importmedia.AudioPermissionHelper.hasAudioPermission(context)) {
            viewModel.scanDeviceMusic(silentIfNoneNew = false)
        } else {
            audioPermissionLauncher.launch(com.example.data.importmedia.AudioPermissionHelper.requiredAudioPermission)
        }
    }

    // Request POST_NOTIFICATIONS on Android 13+ once for playback notification
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* playback still works gracefully if declined */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Zero-permission multi-document SAF audio/video importer
    val mediaImporterLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importLocalFiles(uris)
    }

    val openImportPicker = {
        mediaImporterLauncher.launch(arrayOf("audio/*", "video/mp4"))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isExpanded = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isExpanded && !showSettings) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        currentTrack?.let { active ->
                            FloatingMiniPlayer(
                                track = active,
                                playback = playback,
                                onExpand = { viewModel.setNowPlayingExpanded(true) },
                                onPlayPause = viewModel::togglePlayPause,
                                onNext = viewModel::skipNext,
                            )
                        }
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                            modifier = Modifier.testTag("bottom_nav_bar"),
                        ) {
                            ResonaDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDest = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (isExpanded && !showSettings) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        ResonaDestination.entries.forEach { dest ->
                            val selected = currentDest == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding()),
                ) {
                    val contentBottomPadding = PaddingValues(
                        bottom = innerPadding.calculateBottomPadding() +
                            if (isExpanded && currentTrack != null && !showSettings) 84.dp else 0.dp
                    )

                    if (showSettings) {
                        SettingsScreen(
                            prefs = prefs,
                            audioOutput = audioOutput,
                            onBack = { showSettings = false },
                            onThemeModeChange = viewModel::setThemeMode,
                            onBluetoothAutoPauseChange = viewModel::setBluetoothAutoPause,
                            onBluetoothAutoResumeChange = viewModel::setBluetoothAutoResume,
                            onSmoothTransitionsChange = viewModel::setSmoothTransitionsEnabled,
                            onTransitionDurationChange = viewModel::setTransitionDurationMs,
                            onSkipSilenceChange = viewModel::setSkipSilenceEnabled,
                            onAutoNormalizeVolumeChange = viewModel::setAutoNormalizeVolume,
                            bottomPadding = contentBottomPadding,
                        )
                    } else {
                        when (currentDest) {
                            ResonaDestination.HOME -> HomeScreen(
                                allTracks = allTracks,
                                recentlyPlayed = recentlyPlayed,
                                selectedMood = selectedMood,
                                currentTrackId = currentTrack?.id,
                                playback = playback,
                                audioOutput = audioOutput,
                                hasAudioPermission = hasAudioPermission,
                                isScanningDevice = isScanningDevice,
                                onScanDeviceClick = requestScanDeviceMusic,
                                onSelectMood = viewModel::setMoodFilter,
                                onPlayTrack = viewModel::playTrack,
                                onShuffleAll = { list -> viewModel.playAll(list, shuffle = true) },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onMoreClick = { menuTrack = it },
                                onImportClick = openImportPicker,
                                onOpenSettings = { showSettings = true },
                                bottomPadding = contentBottomPadding,
                            )

                            ResonaDestination.LIBRARY -> LibraryScreen(
                                allTracks = allTracks,
                                playlists = playlists,
                                playlistRefs = playlistRefs,
                                currentTrackId = currentTrack?.id,
                                playback = playback,
                                hasAudioPermission = hasAudioPermission,
                                isScanningDevice = isScanningDevice,
                                lastScanSummary = lastScanSummary,
                                onScanDeviceClick = requestScanDeviceMusic,
                                onImportClick = openImportPicker,
                                onPlayTrack = viewModel::playTrack,
                                onPlayAll = viewModel::playAll,
                                onQueueSelected = viewModel::queueSelectedTracks,
                                onAddSelectedToPlaylist = viewModel::addSelectedToPlaylist,
                                onFavoriteSelected = { viewModel.favoriteSelectedTracks(it, markFavorite = true) },
                                onDeleteSelected = viewModel::deleteSelectedTracks,
                                onRemoveFromPlaylist = viewModel::removeTrackFromPlaylist,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onMoreClick = { menuTrack = it },
                                onCreatePlaylist = viewModel::createPlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist,
                                bottomPadding = contentBottomPadding,
                            )

                            ResonaDestination.SEARCH -> SearchScreen(
                                allTracks = allTracks,
                                downloads = downloads,
                                searchQuery = searchQuery,
                                linkParseState = linkParseState,
                                openMusicState = openMusicState,
                                openAlbumDetailState = openAlbumDetailState,
                                lyricsSearchState = lyricsSearchState,
                                preferLossless = preferLossless,
                                autoFetchLyrics = autoFetchLyrics,
                                currentTrackId = currentTrack?.id,
                                playback = playback,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onParseLink = viewModel::parseMediaLink,
                                onClearLinkState = viewModel::clearLinkParseState,
                                onSearchOpenMusic = viewModel::searchOpenMusic,
                                onSelectOpenAlbum = { viewModel.selectOpenAlbum(it) },
                                onCloseOpenAlbum = viewModel::closeOpenAlbum,
                                onSearchLyrics = viewModel::searchLyricsOnline,
                                onClearLyricsSearch = viewModel::clearLyricsSearch,
                                onApplyLyricsToTrack = viewModel::applyLyricsToTrack,
                                onPreferLosslessChange = viewModel::setPreferLossless,
                                onAutoFetchLyricsChange = viewModel::setAutoFetchLyricsOnDownload,
                                onDownloadSingleOpenTrack = viewModel::downloadSingleOpenTrack,
                                onDownloadOpenAlbumInOrder = viewModel::downloadOpenAlbumInOrder,
                                onSaveBookmark = viewModel::saveBookmarkFromLink,
                                onStartDownload = viewModel::downloadDirectMedia,
                                onCancelDownload = viewModel::cancelDownload,
                                onRemoveDownload = viewModel::removeDownloadTask,
                                onPlayTrack = viewModel::playTrack,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onMoreClick = { menuTrack = it },
                                bottomPadding = contentBottomPadding,
                            )

                            ResonaDestination.EQUALIZER -> EqualizerScreen(
                                eqState = eqState,
                                activePresetName = prefs.activePresetName,
                                presets = presets,
                                audioOutput = audioOutput,
                                playbackSpeed = playback.playbackSpeed,
                                playbackPitch = playback.playbackPitch,
                                sleepTimerSecondsLeft = sleepTimerSecondsLeft,
                                onToggleEnabled = viewModel::setEqEnabled,
                                onBandChange = viewModel::setEqBand,
                                onBassBoostChange = viewModel::setBassBoost,
                                onVirtualizerChange = viewModel::setVirtualizer,
                                onPreampGainChange = viewModel::setPreampGain,
                                onReverbPresetChange = viewModel::setReverbPreset,
                                onChannelBalanceChange = viewModel::setChannelBalance,
                                onSpeedAndPitchChange = viewModel::setPlaybackSpeedAndPitch,
                                onSleepTimerMinutesChange = viewModel::setSleepTimerMinutes,
                                onResetAdvancedAudio = viewModel::resetAdvancedAudio,
                                onSelectPreset = viewModel::applyPreset,
                                onSaveCustomPreset = viewModel::saveCustomPreset,
                                onDeleteCustomPreset = viewModel::deleteCustomPreset,
                                bottomPadding = contentBottomPadding,
                            )
                        }
                    }

                    // Expanded tablet floating mini-player
                    if (isExpanded && !showSettings) {
                        currentTrack?.let { active ->
                            FloatingMiniPlayer(
                                track = active,
                                playback = playback,
                                onExpand = { viewModel.setNowPlayingExpanded(true) },
                                onPlayPause = viewModel::togglePlayPause,
                                onNext = viewModel::skipNext,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = innerPadding.calculateBottomPadding() + 8.dp),
                            )
                        }
                    }
                }
            }
        }

        // Dynamic Full-Screen Now Playing Overlay
        AnimatedVisibility(
            visible = nowPlayingExpanded && currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
        ) {
            currentTrack?.let { active ->
                NowPlayingScreen(
                    track = active,
                    allTracks = allTracks,
                    playback = playback,
                    audioOutput = audioOutput,
                    sleepTimerSecondsLeft = sleepTimerSecondsLeft,
                    isFetchingLyrics = isFetchingLyrics,
                    onFetchLyrics = { viewModel.fetchLyricsForTrack(active) },
                    onCollapse = { viewModel.setNowPlayingExpanded(false) },
                    onPlayPause = viewModel::togglePlayPause,
                    onSeekTo = viewModel::seekTo,
                    onPrevious = viewModel::skipPrevious,
                    onNext = viewModel::skipNext,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleFavorite = { viewModel.toggleFavorite(active) },
                    onToggleVideoMode = { enable -> viewModel.toggleVideoMode(active, enable) },
                    onOpenEqualizer = {
                        showSettings = false
                        currentDest = ResonaDestination.EQUALIZER
                    },
                    onOpenTrackMenu = { menuTrack = active },
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                    onRemoveFromQueue = viewModel::removeFromQueue,
                )
            }
        }
    }

    // Track overflow / metadata editor bottom sheet
    menuTrack?.let { track ->
        // Keep fresh reference from Room flow if updated
        val latest = allTracks.firstOrNull { it.id == track.id } ?: track
        TrackOptionsSheet(
            track = latest,
            playlists = playlists,
            onDismiss = { menuTrack = null },
            onPlayNext = { viewModel.playNextInQueue(latest) },
            onToggleFavorite = { viewModel.toggleFavorite(latest) },
            onAddToPlaylist = { plId, plName -> viewModel.addTrackToPlaylist(plId, latest.id, plName) },
            onSaveMetadata = { title, artist, album, lyrics, mood ->
                viewModel.updateTrackMetadata(latest, title, artist, album, lyrics, mood)
            },
            onAttachCover = { uri -> viewModel.attachCoverArt(latest, uri) },
            onAttachVideo = { uri -> viewModel.attachCompanionVideo(latest, uri) },
            onAttachAudio = { uri -> viewModel.attachAudioToBookmark(latest, uri) },
            onFetchLyricsOnline = { viewModel.fetchLyricsForTrack(latest) },
            onImportLrc = { uri -> viewModel.importLrcForTrack(latest, uri) },
            onDelete = { viewModel.deleteTrack(latest) },
        )
    }
}
