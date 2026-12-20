package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSourceType
import com.example.playback.ActivePlaybackState
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.TrackListRow
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.viewmodel.LibraryFilter

@Composable
fun LibraryScreen(
    allTracks: List<TrackEntity>,
    playlists: List<PlaylistEntity>,
    playlistRefs: List<PlaylistTrackCrossRef>,
    currentTrackId: Long?,
    playback: ActivePlaybackState,
    hasAudioPermission: Boolean,
    isScanningDevice: Boolean,
    lastScanSummary: String?,
    onScanDeviceClick: () -> Unit,
    onImportClick: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>, Boolean) -> Unit,
    onPlayAll: (List<TrackEntity>, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onMoreClick: (TrackEntity) -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    bottomPadding: PaddingValues,
) {
    var selectedFilter by remember { mutableStateOf(LibraryFilter.LOCAL) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var expandedPlaylistId by remember { mutableStateOf<Long?>(null) }

    val localCount = remember(allTracks) {
        allTracks.count {
            it.sourceEnum == TrackSourceType.LOCAL_IMPORT || it.sourceEnum == TrackSourceType.DIRECT_DOWNLOAD
        }
    }

    val displayedTracks = remember(allTracks, selectedFilter) {
        when (selectedFilter) {
            LibraryFilter.ALL -> allTracks
            LibraryFilter.FAVORITES -> allTracks.filter { it.isFavorite }
            LibraryFilter.LOCAL -> allTracks.filter {
                it.sourceEnum == TrackSourceType.LOCAL_IMPORT || it.sourceEnum == TrackSourceType.DIRECT_DOWNLOAD
            }
            LibraryFilter.VIDEO -> allTracks.filter { it.hasVideo }
            LibraryFilter.PLAYLISTS -> emptyList()
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("library_screen"),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "$localCount phone songs · ${allTracks.size} total · ${playlists.size} playlists",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = { showCreatePlaylist = true },
                    shape = CircleShape,
                    modifier = Modifier.testTag("new_playlist_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Playlist")
                }
            }
        }

        // Dedicated Local Music Auto-Scan Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (!hasAudioPermission) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(20.dp),
                    )
                    .testTag("library_local_music_card"),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isScanningDevice) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Smartphone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Music (On Phone)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = lastScanSummary ?: if (hasAudioPermission) {
                                    "$localCount song(s) detected on your device"
                                } else {
                                    "Allow audio access to auto-detect all songs on your phone"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onScanDeviceClick,
                            enabled = !isScanningDevice,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("library_scan_device_button"),
                        ) {
                            Icon(
                                imageVector = if (hasAudioPermission) Icons.Rounded.Refresh else Icons.Rounded.Smartphone,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    isScanningDevice -> "Scanning…"
                                    hasAudioPermission -> "Rescan Phone"
                                    else -> "Scan Phone Songs"
                                },
                                maxLines = 1,
                            )
                        }

                        OutlinedButton(
                            onClick = onImportClick,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("library_import_button"),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pick Files", maxLines = 1)
                        }
                    }
                }
            }
        }

        // Filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryFilter.entries) { filter ->
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier.testTag("lib_filter_${filter.name.lowercase()}"),
                    )
                }
            }
        }

        if (selectedFilter == LibraryFilter.PLAYLISTS) {
            if (playlists.isEmpty()) {
                item {
                    EmptyLibraryMessage(
                        title = "No playlists yet",
                        subtitle = "Create a custom playlist to organize your favorite offline tracks.",
                    )
                }
            } else {
                items(playlists, key = { "pl_${it.id}" }) { playlist ->
                    val trackIds = playlistRefs.filter { it.playlistId == playlist.id }.map { it.trackId }
                    val plTracks = trackIds.mapNotNull { id -> allTracks.firstOrNull { it.id == id } }
                    val isExpanded = expandedPlaylistId == playlist.id

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                            .clickable {
                                expandedPlaylistId = if (isExpanded) null else playlist.id
                            },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TrackCoverArt(
                                    coverKey = playlist.coverKey,
                                    coverUri = null,
                                    modifier = Modifier.size(54.dp),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${plTracks.size} tracks" +
                                            if (playlist.description.isNotBlank()) " · ${playlist.description}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { onPlayAll(plTracks, false) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play playlist",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(onClick = { onDeletePlaylist(playlist) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete playlist",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (isExpanded) {
                                Spacer(modifier = Modifier.height(8.dp))
                                if (plTracks.isEmpty()) {
                                    Text(
                                        text = "Add tracks via any track's ⋮ menu.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                    )
                                } else {
                                    plTracks.forEach { t ->
                                        TrackListRow(
                                            track = t,
                                            isActive = t.id == currentTrackId,
                                            isPlaying = playback.isPlaying && t.id == currentTrackId,
                                            onPlayClick = { onPlayTrack(t, plTracks, false) },
                                            onFavoriteClick = { onToggleFavorite(t) },
                                            onMoreClick = { onMoreClick(t) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (displayedTracks.isEmpty()) {
                item {
                    EmptyLibraryMessage(
                        title = "Nothing here yet",
                        subtitle = when (selectedFilter) {
                            LibraryFilter.FAVORITES -> "Tap the heart on any track to keep it handy here."
                            LibraryFilter.LOCAL -> if (hasAudioPermission) {
                                "No music files detected on your phone yet. Tap \"Rescan Phone\" above or \"Pick Files\" to import."
                            } else {
                                "Tap \"Scan Phone Songs\" above to grant audio access and automatically load all songs from your phone."
                            }
                            LibraryFilter.VIDEO -> "Link a companion MP4 video to any track from its menu."
                            else -> "Import local music files to build your offline collection."
                        },
                    )
                }
            } else {
                items(displayedTracks, key = { "lib_${it.id}" }) { track ->
                    TrackListRow(
                        track = track,
                        isActive = track.id == currentTrackId,
                        isPlaying = playback.isPlaying && track.id == currentTrackId,
                        onPlayClick = { onPlayTrack(track, displayedTracks, false) },
                        onFavoriteClick = { onToggleFavorite(track) },
                        onMoreClick = { onMoreClick(track) },
                    )
                }
            }
        }
    }

    if (showCreatePlaylist) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylist = false },
            onCreate = onCreatePlaylist,
        )
    }
}

@Composable
private fun EmptyLibraryMessage(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
