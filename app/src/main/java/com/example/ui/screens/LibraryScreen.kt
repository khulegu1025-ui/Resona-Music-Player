package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSourceType
import com.example.playback.ActivePlaybackState
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.TrackListRow
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibrarySortOrder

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
    onQueueSelected: (List<TrackEntity>) -> Unit,
    onAddSelectedToPlaylist: (Long, String, List<TrackEntity>) -> Unit,
    onFavoriteSelected: (List<TrackEntity>) -> Unit,
    onDeleteSelected: (List<TrackEntity>) -> Unit,
    onRemoveFromPlaylist: (Long, Long) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onMoreClick: (TrackEntity) -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    bottomPadding: PaddingValues,
) {
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var sortOrder by remember { mutableStateOf(LibrarySortOrder.RECENT) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var openPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    // Multi-select state
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchPlaylistPicker by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val openPlaylist = remember(openPlaylistId, playlists) {
        playlists.firstOrNull { it.id == openPlaylistId }
    }

    BackHandler(enabled = selectionMode || openPlaylist != null) {
        when {
            selectionMode -> {
                selectionMode = false
                selectedIds = emptySet()
            }
            openPlaylist != null -> openPlaylistId = null
        }
    }

    val filteredAndSorted = remember(allTracks, selectedFilter, sortOrder) {
        val base = when (selectedFilter) {
            LibraryFilter.LOCAL -> allTracks.filter {
                it.sourceEnum == TrackSourceType.LOCAL_IMPORT || it.sourceEnum == TrackSourceType.DIRECT_DOWNLOAD
            }
            LibraryFilter.ALL -> allTracks
            LibraryFilter.FAVORITES -> allTracks.filter { it.isFavorite }
            LibraryFilter.VIDEO -> allTracks.filter { it.hasVideo }
            LibraryFilter.PLAYLISTS -> emptyList()
        }
        when (sortOrder) {
            LibrarySortOrder.RECENT -> base.sortedByDescending { it.addedAt }
            LibrarySortOrder.TITLE -> base.sortedBy { it.title.lowercase() }
            LibrarySortOrder.ARTIST -> base.sortedBy { it.artist.lowercase() }
            LibrarySortOrder.DURATION -> base.sortedByDescending { it.durationMs }
        }
    }

    val selectedTracks = remember(allTracks, selectedIds) {
        allTracks.filter { it.id in selectedIds }
    }

    val toggleSelect: (TrackEntity) -> Unit = { track ->
        val next = if (track.id in selectedIds) selectedIds - track.id else selectedIds + track.id
        selectedIds = next
        if (next.isEmpty()) selectionMode = false
    }

    val localCount = remember(allTracks) {
        allTracks.count {
            it.sourceEnum == TrackSourceType.LOCAL_IMPORT || it.sourceEnum == TrackSourceType.DIRECT_DOWNLOAD
        }
    }

    // Dedicated Playlist Detail View
    if (openPlaylist != null) {
        val plTrackIds = playlistRefs.filter { it.playlistId == openPlaylist.id }.map { it.trackId }
        val plTracks = plTrackIds.mapNotNull { id -> allTracks.firstOrNull { it.id == id } }
        PlaylistDetailView(
            playlist = openPlaylist,
            tracks = plTracks,
            currentTrackId = currentTrackId,
            playback = playback,
            onBack = { openPlaylistId = null },
            onPlayAll = { shuffle -> onPlayAll(plTracks, shuffle) },
            onPlayTrack = { t -> onPlayTrack(t, plTracks, false) },
            onToggleFavorite = onToggleFavorite,
            onMoreClick = onMoreClick,
            onRemoveFromPlaylist = { track -> onRemoveFromPlaylist(openPlaylist.id, track.id) },
            onDeletePlaylist = {
                onDeletePlaylist(openPlaylist)
                openPlaylistId = null
            },
            bottomPadding = bottomPadding,
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("library_screen"),
    ) {
        // Clean compact header OR active multi-select contextual bar
        item {
            if (selectionMode) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    selectionMode = false
                                    selectedIds = emptySet()
                                },
                                modifier = Modifier.testTag("lib_selection_close"),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Exit selection")
                            }
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    val pool = if (selectedFilter == LibraryFilter.PLAYLISTS) allTracks else filteredAndSorted
                                    selectedIds = if (selectedIds.size == pool.size && pool.isNotEmpty()) {
                                        emptySet()
                                    } else {
                                        pool.map { it.id }.toSet()
                                    }
                                },
                                modifier = Modifier.testTag("lib_selection_all"),
                            ) {
                                Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                            }
                        }

                        // Compact batch action row
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            item {
                                BatchPill("Play", Icons.Rounded.PlayArrow) {
                                    onPlayAll(selectedTracks, false)
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }
                            }
                            item {
                                BatchPill("Queue", Icons.AutoMirrored.Rounded.QueueMusic) {
                                    onQueueSelected(selectedTracks)
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }
                            }
                            item {
                                BatchPill("Playlist", Icons.AutoMirrored.Rounded.PlaylistAdd) {
                                    showBatchPlaylistPicker = true
                                }
                            }
                            item {
                                BatchPill("Favorite", Icons.Rounded.Favorite) {
                                    onFavoriteSelected(selectedTracks)
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }
                            }
                            item {
                                BatchPill(
                                    label = "Delete",
                                    icon = Icons.Rounded.DeleteOutline,
                                    tint = MaterialTheme.colorScheme.error,
                                ) {
                                    showBatchDeleteConfirm = true
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "$localCount local · ${allTracks.size} total · ${playlists.size} playlists",
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Subtle compact action icons — zero bulky card taking up space!
                    IconButton(
                        onClick = {
                            if (filteredAndSorted.isNotEmpty()) {
                                selectionMode = true
                            }
                        },
                        modifier = Modifier.testTag("lib_enter_select_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Checklist,
                            contentDescription = "Select multiple songs",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    IconButton(
                        onClick = onScanDeviceClick,
                        enabled = !isScanningDevice,
                        modifier = Modifier.testTag("lib_compact_scan_btn"),
                    ) {
                        if (isScanningDevice) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rescan phone music",
                                tint = if (hasAudioPermission) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("lib_overflow_menu_btn"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Library options",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("New Playlist") },
                                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showCreatePlaylist = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (hasAudioPermission) "Rescan Phone Storage" else "Scan Phone Songs") },
                                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onScanDeviceClick()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import Audio / Video Files") },
                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onImportClick()
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Sort: ${sortOrder.label}") },
                                leadingIcon = { Icon(Icons.Rounded.Sort, contentDescription = null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showSortMenu = true
                                },
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            LibrarySortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            color = if (sortOrder == order) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = {
                                        sortOrder = order
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Always-visible sleek Playlists Shelf (so playlists are NEVER hidden!)
        if (!selectionMode) {
            item {
                SectionHeader(
                    title = "Playlists",
                    actionLabel = "+ New",
                    onActionClick = { showCreatePlaylist = true },
                    topPadding = 4.dp,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(playlists, key = { "shelf_pl_${it.id}" }) { playlist ->
                        val plTracks = playlistRefs
                            .filter { it.playlistId == playlist.id }
                            .mapNotNull { ref -> allTracks.firstOrNull { it.id == ref.trackId } }
                        PlaylistShelfCard(
                            playlist = playlist,
                            trackCount = plTracks.size,
                            onOpen = { openPlaylistId = playlist.id },
                            onPlay = { onPlayAll(plTracks, false) },
                        )
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .width(126.dp)
                                .height(148.dp)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(16.dp),
                                )
                                .clickable { showCreatePlaylist = true }
                                .testTag("shelf_new_playlist_card"),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "New Playlist",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "New Playlist",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact segmented filter pills + quick Play/Shuffle bar
        item {
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryFilter.entries) { filter ->
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.testTag("lib_filter_${filter.name.lowercase()}"),
                    )
                }
            }
        }

        // Quick Shuffle / Sort sub-bar when browsing songs
        if (selectedFilter != LibraryFilter.PLAYLISTS && filteredAndSorted.isNotEmpty() && !selectionMode) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${filteredAndSorted.size} track(s) · ${sortOrder.label}",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onPlayAll(filteredAndSorted, false) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Play All")
                        }
                        TextButton(onClick = { onPlayAll(filteredAndSorted, true) }) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Shuffle")
                        }
                    }
                }
            }
        }

        if (selectedFilter == LibraryFilter.PLAYLISTS) {
            if (playlists.isEmpty()) {
                item {
                    EmptyLibraryMessage(
                        title = "No playlists yet",
                        subtitle = "Create a playlist to organize your favorite offline tracks.",
                    )
                }
            } else {
                items(playlists, key = { "pl_${it.id}" }) { playlist ->
                    val plTracks = playlistRefs
                        .filter { it.playlistId == playlist.id }
                        .mapNotNull { ref -> allTracks.firstOrNull { it.id == ref.trackId } }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                            .clickable { openPlaylistId = playlist.id },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackCoverArt(
                                coverKey = playlist.coverKey,
                                coverUri = plTracks.firstOrNull()?.coverUri,
                                modifier = Modifier.size(56.dp),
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
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play playlist", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onDeletePlaylist(playlist) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else {
            if (filteredAndSorted.isEmpty()) {
                item {
                    EmptyLibraryMessage(
                        title = "No songs here yet",
                        subtitle = when (selectedFilter) {
                            LibraryFilter.FAVORITES -> "Tap the heart on any song to save it here."
                            LibraryFilter.LOCAL -> lastScanSummary ?: "Tap the refresh icon in the top-right to scan your phone storage, or use the menu to pick files."
                            LibraryFilter.VIDEO -> "Link a companion MP4 video to any track from its menu."
                            else -> "Scan your phone storage or import audio files from the top menu."
                        },
                        actionLabel = if (selectedFilter == LibraryFilter.LOCAL) {
                            if (hasAudioPermission) "Rescan Phone" else "Scan Phone Songs"
                        } else null,
                        onAction = if (selectedFilter == LibraryFilter.LOCAL) onScanDeviceClick else null,
                    )
                }
            } else {
                items(filteredAndSorted, key = { "lib_${it.id}" }) { track ->
                    val isSelected = track.id in selectedIds
                    TrackListRow(
                        track = track,
                        isActive = track.id == currentTrackId,
                        isPlaying = playback.isPlaying && track.id == currentTrackId,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        onPlayClick = {
                            if (selectionMode) {
                                toggleSelect(track)
                            } else {
                                onPlayTrack(track, filteredAndSorted, false)
                            }
                        },
                        onLongClick = {
                            selectionMode = true
                            toggleSelect(track)
                        },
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

    if (showBatchPlaylistPicker) {
        AlertDialog(
            onDismissRequest = { showBatchPlaylistPicker = false },
            title = { Text("Add ${selectedTracks.size} songs to playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (playlists.isEmpty()) {
                        Text("Create your first playlist to organize these tracks.")
                    }
                    playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onAddSelectedToPlaylist(pl.id, pl.name, selectedTracks)
                                    showBatchPlaylistPicker = false
                                    selectionMode = false
                                    selectedIds = emptySet()
                                }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(pl.name, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showBatchPlaylistPicker = false
                    showCreatePlaylist = true
                }) { Text("New Playlist") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchPlaylistPicker = false }) { Text("Cancel") }
            },
        )
    }

    if (showBatchDeleteConfirm) {
        val removableCount = selectedTracks.count { it.sourceEnum != TrackSourceType.BUNDLED }
        AlertDialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            title = { Text("Remove selected songs?") },
            text = {
                Text("This will remove $removableCount song(s) from Resona's library. Your original phone files stay safe on storage.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteSelected(selectedTracks)
                        showBatchDeleteConfirm = false
                        selectionMode = false
                        selectedIds = emptySet()
                    },
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PlaylistShelfCard(
    playlist: PlaylistEntity,
    trackCount: Int,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .width(142.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("playlist_shelf_${playlist.id}"),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
            ) {
                TrackCoverArt(
                    coverKey = playlist.coverKey,
                    coverUri = null,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${playlist.name}",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$trackCount tracks",
                style = MonoTimeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: PlaylistEntity,
    tracks: List<TrackEntity>,
    currentTrackId: Long?,
    playback: ActivePlaybackState,
    onBack: () -> Unit,
    onPlayAll: (Boolean) -> Unit,
    onPlayTrack: (TrackEntity) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onMoreClick: (TrackEntity) -> Unit,
    onRemoveFromPlaylist: (TrackEntity) -> Unit,
    onDeletePlaylist: () -> Unit,
    bottomPadding: PaddingValues,
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                IconButton(onClick = onDeletePlaylist) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackCoverArt(
                    coverKey = playlist.coverKey,
                    coverUri = tracks.firstOrNull()?.coverUri,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(92.dp),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PLAYLIST",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = playlist.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                    )
                    if (playlist.description.isNotBlank()) {
                        Text(
                            text = playlist.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${tracks.size} track(s)",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                Button(
                    onClick = { onPlayAll(false) },
                    enabled = tracks.isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Play All")
                }
                OutlinedButton(
                    onClick = { onPlayAll(true) },
                    enabled = tracks.isNotEmpty(),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Shuffle")
                }
            }
        }
        if (tracks.isEmpty()) {
            item {
                EmptyLibraryMessage(
                    title = "Playlist is empty",
                    subtitle = "Long-press songs in Library to multi-select and add them here in one tap.",
                )
            }
        } else {
            items(tracks, key = { "pldetail_${it.id}" }) { track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        TrackListRow(
                            track = track,
                            isActive = track.id == currentTrackId,
                            isPlaying = playback.isPlaying && track.id == currentTrackId,
                            onPlayClick = { onPlayTrack(track) },
                            onFavoriteClick = { onToggleFavorite(track) },
                            onMoreClick = { onMoreClick(track) },
                        )
                    }
                    IconButton(onClick = { onRemoveFromPlaylist(track) }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove from playlist",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
        }
    }
}

@Composable
private fun EmptyLibraryMessage(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(46.dp),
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
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(14.dp))
            Button(onClick = onAction, shape = CircleShape) {
                Text(actionLabel)
            }
        }
    }
}
