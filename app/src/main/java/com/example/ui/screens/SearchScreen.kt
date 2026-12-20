package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.FormatUtils
import com.example.data.model.TrackEntity
import com.example.data.network.LyricsLookupResult
import com.example.data.network.OpenAudioAlbumResult
import com.example.data.network.OpenAudioTrack
import com.example.data.network.ParsedMediaLink
import com.example.playback.ActivePlaybackState
import com.example.ui.components.FormatBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.TrackListRow
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.viewmodel.LinkParseUiState
import com.example.ui.viewmodel.LyricsSearchUiState
import com.example.ui.viewmodel.OpenAlbumDetailUiState
import com.example.ui.viewmodel.OpenMusicUiState

private enum class SearchModeTab(val label: String, val icon: ImageVector) {
    OPEN_AUDIO("Open", Icons.Rounded.Public),
    LYRICS("Lyrics", Icons.Rounded.Lyrics),
    LINK_PARSER("Links", Icons.Rounded.Link),
    LIBRARY("Library", Icons.Rounded.Search),
}

private val OPEN_GENRE_CHIPS = listOf("Jazz", "Lo-Fi", "Ambient", "Piano", "Synthwave", "Classical")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    allTracks: List<TrackEntity>,
    downloads: List<DownloadTaskEntity>,
    searchQuery: String,
    linkParseState: LinkParseUiState,
    openMusicState: OpenMusicUiState,
    openAlbumDetailState: OpenAlbumDetailUiState,
    lyricsSearchState: LyricsSearchUiState,
    preferLossless: Boolean,
    autoFetchLyrics: Boolean,
    currentTrackId: Long?,
    playback: ActivePlaybackState,
    onSearchQueryChange: (String) -> Unit,
    onParseLink: (String) -> Unit,
    onClearLinkState: () -> Unit,
    onSearchOpenMusic: (String) -> Unit,
    onSelectOpenAlbum: (OpenAudioAlbumResult) -> Unit,
    onCloseOpenAlbum: () -> Unit,
    onSearchLyrics: (String) -> Unit,
    onClearLyricsSearch: () -> Unit,
    onApplyLyricsToTrack: (TrackEntity, LyricsLookupResult) -> Unit,
    onPreferLosslessChange: (Boolean) -> Unit,
    onAutoFetchLyricsChange: (Boolean) -> Unit,
    onDownloadSingleOpenTrack: (OpenAudioTrack) -> Unit,
    onDownloadOpenAlbumInOrder: (OpenAudioAlbumResult, List<OpenAudioTrack>) -> Unit,
    onSaveBookmark: (ParsedMediaLink) -> Unit,
    onStartDownload: (ParsedMediaLink, String) -> Unit,
    onCancelDownload: (Long) -> Unit,
    onRemoveDownload: (Long) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onMoreClick: (TrackEntity) -> Unit,
    bottomPadding: PaddingValues,
) {
    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableStateOf(SearchModeTab.OPEN_AUDIO) }
    var openQuery by rememberSaveable { mutableStateOf("") }
    var lyricsQuery by rememberSaveable { mutableStateOf("") }
    var pendingLyricsToAttach by remember { mutableStateOf<LyricsLookupResult?>(null) }
    var linkInput by rememberSaveable { mutableStateOf("") }
    var selectedFormat by rememberSaveable { mutableStateOf("MP3") }

    if (activeTab == SearchModeTab.OPEN_AUDIO && openAlbumDetailState !is OpenAlbumDetailUiState.Closed) {
        BackHandler(onBack = onCloseOpenAlbum)
    }

    val matchingTracks = remember(allTracks, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else {
            val q = searchQuery.trim().lowercase()
            allTracks.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) ||
                    it.lyricsLrc.lowercase().contains(q)
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("search_screen"),
    ) {
        item {
            Column {
                Text(
                    text = "Discover & Parse",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Open-access FLAC/MP3 search, batch links & offline library",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Segmented mode selector
        item {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SearchModeTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable { activeTab = tab }
                                .padding(horizontal = 6.dp, vertical = 12.dp)
                                .testTag("search_tab_${tab.name.lowercase()}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        when (activeTab) {
            SearchModeTab.OPEN_AUDIO -> {
                if (openAlbumDetailState !is OpenAlbumDetailUiState.Closed) {
                    // Ordered album tracklist detail view
                    item {
                        val album = when (openAlbumDetailState) {
                            is OpenAlbumDetailUiState.Loading -> openAlbumDetailState.album
                            is OpenAlbumDetailUiState.Success -> openAlbumDetailState.album
                            is OpenAlbumDetailUiState.Error -> openAlbumDetailState.album
                            OpenAlbumDetailUiState.Closed -> return@item
                        }
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = onCloseOpenAlbum,
                                        modifier = Modifier.testTag("open_album_back_btn"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                            contentDescription = "Back to search results",
                                        )
                                    }
                                    TrackCoverArt(
                                        coverKey = "amber",
                                        coverUri = album.coverUrl,
                                        modifier = Modifier.size(60.dp),
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        FormatBadge(label = album.licenseLabel)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = album.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = buildString {
                                                append(album.artist)
                                                if (album.year.isNotBlank()) append(" · ${album.year}")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Quality + Auto-Lyrics controls
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilterChip(
                                        selected = preferLossless,
                                        onClick = { onPreferLosslessChange(true) },
                                        label = { Text("FLAC / Best") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                        modifier = Modifier.testTag("quality_flac_chip"),
                                    )
                                    FilterChip(
                                        selected = !preferLossless,
                                        onClick = { onPreferLosslessChange(false) },
                                        label = { Text("MP3") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                        modifier = Modifier.testTag("quality_mp3_chip"),
                                    )
                                    FilterChip(
                                        selected = autoFetchLyrics,
                                        onClick = { onAutoFetchLyricsChange(!autoFetchLyrics) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("Auto-Lyrics") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.tertiary,
                                        ),
                                        modifier = Modifier.testTag("auto_lyrics_chip"),
                                    )
                                }

                                if (openAlbumDetailState is OpenAlbumDetailUiState.Success) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            onDownloadOpenAlbumInOrder(openAlbumDetailState.album, openAlbumDetailState.tracks)
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("download_album_in_order_btn"),
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Download All in Order (${openAlbumDetailState.tracks.size})")
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Saves tracks sequentially into a new matching playlist in Library" +
                                            if (autoFetchLyrics) " and fetches synced lyrics when available." else ".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    when (openAlbumDetailState) {
                        is OpenAlbumDetailUiState.Loading -> {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Loading ordered tracklist…", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }

                        is OpenAlbumDetailUiState.Error -> {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = openAlbumDetailState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            }
                        }

                        is OpenAlbumDetailUiState.Success -> {
                            items(openAlbumDetailState.tracks, key = { "open_trk_${it.trackNumber}_${it.downloadUrl}" }) { track ->
                                OpenTrackRow(
                                    track = track,
                                    onDownload = { onDownloadSingleOpenTrack(track) },
                                )
                            }
                        }

                        OpenAlbumDetailUiState.Closed -> Unit
                    }
                } else {
                    // Open-access music search bar & preferences
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Public,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Open Audio Search",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "Internet Archive · Creative Commons & Public Domain",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = openQuery,
                                    onValueChange = { openQuery = it },
                                    placeholder = { Text("Search jazz, lo-fi, ambient, piano, synthwave…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    trailingIcon = {
                                        if (openQuery.isNotEmpty()) {
                                            IconButton(onClick = { openQuery = "" }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_audio_search_input"),
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilterChip(
                                        selected = preferLossless,
                                        onClick = { onPreferLosslessChange(true) },
                                        label = { Text("FLAC / Best") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    )
                                    FilterChip(
                                        selected = !preferLossless,
                                        onClick = { onPreferLosslessChange(false) },
                                        label = { Text("MP3") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                                        ),
                                    )
                                    FilterChip(
                                        selected = autoFetchLyrics,
                                        onClick = { onAutoFetchLyricsChange(!autoFetchLyrics) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text("Auto-Lyrics") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.tertiary,
                                        ),
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Button(
                                    onClick = { onSearchOpenMusic(openQuery) },
                                    enabled = openQuery.isNotBlank() && openMusicState !is OpenMusicUiState.Loading,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_audio_search_btn"),
                                ) {
                                    if (openMusicState is OpenMusicUiState.Loading) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Searching Archive…")
                                    } else {
                                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Search Open Music")
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    OPEN_GENRE_CHIPS.forEach { genre ->
                                        FilterChip(
                                            selected = openQuery.equals(genre, ignoreCase = true),
                                            onClick = {
                                                openQuery = genre
                                                onSearchOpenMusic(genre)
                                            },
                                            label = { Text(genre) },
                                            modifier = Modifier.testTag("genre_chip_${genre.lowercase()}"),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (openMusicState) {
                        is OpenMusicUiState.Error -> {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = openMusicState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            }
                        }

                        is OpenMusicUiState.Success -> {
                            item {
                                SectionHeader(
                                    title = "Results for \"${openMusicState.query}\" (${openMusicState.albums.size})",
                                    topPadding = 4.dp,
                                )
                            }
                            items(openMusicState.albums, key = { "open_alb_${it.identifier}" }) { album ->
                                OpenAlbumCard(
                                    album = album,
                                    onClick = { onSelectOpenAlbum(album) },
                                )
                            }
                        }

                        else -> {
                            item {
                                Text(
                                    text = "Searches public-domain and Creative Commons music collections (Internet Archive) for legal high-quality FLAC/MP3 downloads with optional synced lyrics via LRCLIB.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            SearchModeTab.LYRICS -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lyrics,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Search & Attach Lyrics",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Find timed .lrc lyrics on LRCLIB and add to any song",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = lyricsQuery,
                                onValueChange = { lyricsQuery = it },
                                placeholder = { Text("Song title, artist, or lyric phrase…") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (lyricsQuery.isNotEmpty()) {
                                        IconButton(onClick = {
                                            lyricsQuery = ""
                                            onClearLyricsSearch()
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear lyrics query")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lyrics_search_input"),
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = { onSearchLyrics(lyricsQuery) },
                                enabled = lyricsQuery.isNotBlank() && lyricsSearchState !is LyricsSearchUiState.Loading,
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lyrics_search_btn"),
                            ) {
                                if (lyricsSearchState is LyricsSearchUiState.Loading) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Searching LRCLIB…")
                                } else {
                                    Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Search Lyrics")
                                }
                            }
                        }
                    }
                }

                when (lyricsSearchState) {
                    is LyricsSearchUiState.Error -> {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = lyricsSearchState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }

                    is LyricsSearchUiState.Success -> {
                        item {
                            SectionHeader(
                                title = "Lyrics Matches (${lyricsSearchState.results.size})",
                                topPadding = 4.dp,
                            )
                        }
                        items(
                            lyricsSearchState.results,
                            key = { "lrc_${it.id}_${it.title}_${it.durationSec}" },
                        ) { res ->
                            LyricsSearchResultCard(
                                result = res,
                                onAddToSong = { pendingLyricsToAttach = res },
                            )
                        }
                    }

                    else -> {
                        item {
                            Text(
                                text = "Search any song title or artist to preview synced lyrics and attach them directly to your preferred song in Library.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }

            SearchModeTab.LINK_PARSER -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Link Parser & Batch Downloader",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = ".m3u playlists, RSS feeds, multi-URL batches & oEmbed",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = linkInput,
                                onValueChange = { linkInput = it },
                                placeholder = { Text("Paste direct .mp3/.mp4 URLs (one per line), .m3u playlist, RSS feed, or Spotify/YouTube link") },
                                minLines = 1,
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                trailingIcon = {
                                    if (linkInput.isNotEmpty()) {
                                        IconButton(onClick = {
                                            linkInput = ""
                                            onClearLinkState()
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear URL")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("link_parser_input"),
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            FilterChip(
                                selected = autoFetchLyrics,
                                onClick = { onAutoFetchLyricsChange(!autoFetchLyrics) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Auto-fetch synced lyrics (LRCLIB)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.tertiary,
                                ),
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = { onParseLink(linkInput) },
                                enabled = linkInput.isNotBlank() && linkParseState !is LinkParseUiState.Loading,
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parse_link_button"),
                            ) {
                                if (linkParseState is LinkParseUiState.Loading) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Analyzing…")
                                } else {
                                    Text("Fetch / Parse")
                                }
                            }

                            when (linkParseState) {
                                is LinkParseUiState.Error -> {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = linkParseState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(12.dp),
                                        )
                                    }
                                }

                                is LinkParseUiState.Success -> {
                                    val parsed = linkParseState.result
                                    val hasBatch = parsed.batchItems.isNotEmpty()
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TrackCoverArt(
                                                    coverKey = if (parsed.isDirectDownloadable) "analog" else "midnight",
                                                    coverUri = parsed.thumbnailUrl,
                                                    modifier = Modifier.size(62.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    FormatBadge(label = parsed.sourceKind.label)
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = parsed.title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = parsed.artist +
                                                            if (parsed.contentLengthBytes > 0) " · ${FormatUtils.formatBytes(parsed.contentLengthBytes)}" else "",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = parsed.complianceNote,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )

                                            if (hasBatch) {
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                                    ) {
                                                        parsed.batchItems.take(6).forEachIndexed { idx, item ->
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically,
                                                            ) {
                                                                Text(
                                                                    text = "${idx + 1}. ${item.title}",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MaterialTheme.colorScheme.onSurface,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f),
                                                                )
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Text(
                                                                    text = item.detectedFormat,
                                                                    style = MonoTimeStyle,
                                                                    color = MaterialTheme.colorScheme.primary,
                                                                )
                                                            }
                                                        }
                                                        if (parsed.batchItems.size > 6) {
                                                            Text(
                                                                text = "…and ${parsed.batchItems.size - 6} more track(s)",
                                                                style = MonoTimeStyle,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            if (parsed.isDirectDownloadable) {
                                                Spacer(modifier = Modifier.height(10.dp))
                                                if (!hasBatch) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        listOf("MP3", "MP4").forEach { fmt ->
                                                            FilterChip(
                                                                selected = selectedFormat == fmt,
                                                                onClick = { selectedFormat = fmt },
                                                                label = { Text(fmt) },
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                }
                                                Button(
                                                    onClick = { onStartDownload(parsed, selectedFormat) },
                                                    shape = CircleShape,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("start_direct_download_btn"),
                                                ) {
                                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        if (hasBatch) "Download All in Order (${parsed.batchItems.size})"
                                                        else "Download $selectedFormat Offline"
                                                    )
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.height(10.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { onSaveBookmark(parsed) },
                                                        shape = CircleShape,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .testTag("save_link_bookmark_btn"),
                                                    ) {
                                                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("Save Card")
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            runCatching {
                                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(parsed.originalUrl)))
                                                            }
                                                        },
                                                        shape = CircleShape,
                                                    ) {
                                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Open")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                else -> Unit
                            }
                        }
                    }
                }
            }

            SearchModeTab.LIBRARY -> {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search tracks, artists, albums, lyrics…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_query_input"),
                    )
                }

                if (searchQuery.isNotBlank()) {
                    item {
                        SectionHeader(title = "Library Matches (${matchingTracks.size})", topPadding = 4.dp)
                    }
                    if (matchingTracks.isEmpty()) {
                        item {
                            Text(
                                text = "No offline tracks matched \"$searchQuery\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        items(matchingTracks, key = { "search_${it.id}" }) { track ->
                            TrackListRow(
                                track = track,
                                isActive = track.id == currentTrackId,
                                isPlaying = playback.isPlaying && track.id == currentTrackId,
                                onPlayClick = { onPlayTrack(track, matchingTracks, false) },
                                onFavoriteClick = { onToggleFavorite(track) },
                                onMoreClick = { onMoreClick(track) },
                            )
                        }
                    }
                } else {
                    item {
                        Text(
                            text = "Tip: You can search inside synced lyrics too, e.g. \"obsidian\" or \"horizon\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }

        // Downloads Queue (always visible when active across tabs)
        if (downloads.isNotEmpty()) {
            item {
                SectionHeader(title = "Download Queue (${downloads.size})", topPadding = 6.dp)
            }
            items(downloads, key = { "dl_${it.id}" }) { task ->
                DownloadTaskCard(
                    task = task,
                    onCancel = { onCancelDownload(task.id) },
                    onRemove = { onRemoveDownload(task.id) },
                )
            }
        }
    }

    pendingLyricsToAttach?.let { chosenLyrics ->
        AttachLyricsToSongDialog(
            lyrics = chosenLyrics,
            allTracks = allTracks,
            currentTrackId = currentTrackId,
            onDismiss = { pendingLyricsToAttach = null },
            onSelectTrack = { target ->
                onApplyLyricsToTrack(target, chosenLyrics)
                pendingLyricsToAttach = null
            },
        )
    }
}

@Composable
private fun LyricsSearchResultCard(
    result: LyricsLookupResult,
    onAddToSong: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val preview = remember(result) {
        result.bestText.orEmpty()
            .lines()
            .filter { it.isNotBlank() }
            .take(if (expanded) 18 else 3)
            .joinToString("\n")
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatBadge(
                        label = when {
                            result.isSynced -> "SYNCED LRC"
                            !result.plainLyrics.isNullOrBlank() -> "PLAIN"
                            else -> "INSTRUMENTAL"
                        },
                        accent = if (result.isSynced) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                        container = if (result.isSynced) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                    if (result.durationSec > 0) {
                        Text(
                            text = FormatUtils.formatTime(result.durationSec * 1000L),
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (preview.isNotBlank()) {
                    Text(
                        text = if (expanded) "Hide" else "Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = result.title.ifBlank { "Untitled" },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(result.artist.ifBlank { "Unknown Artist" })
                    if (result.albumName.isNotBlank()) append(" · ${result.albumName}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (preview.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            if (result.bestText != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onAddToSong,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attach_lyrics_btn_${result.id}"),
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add to Song")
                }
            }
        }
    }
}

@Composable
private fun AttachLyricsToSongDialog(
    lyrics: LyricsLookupResult,
    allTracks: List<TrackEntity>,
    currentTrackId: Long?,
    onDismiss: () -> Unit,
    onSelectTrack: (TrackEntity) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    val orderedTracks = remember(allTracks, filter, currentTrackId, lyrics) {
        val q = filter.trim().lowercase()
        val lyrTitle = lyrics.title.lowercase()
        allTracks
            .filter {
                q.isBlank() ||
                    it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<TrackEntity> { it.id == currentTrackId }
                    .thenByDescending { it.title.lowercase().contains(lyrTitle) && lyrTitle.length >= 3 }
                    .thenBy { it.title.lowercase() }
            )
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Lyrics to Song") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Attaching \"${lyrics.title}\" by ${lyrics.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Filter your songs…") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.height(260.dp),
                ) {
                    items(orderedTracks, key = { "pick_${it.id}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectTrack(track) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrackCoverArt(
                                coverKey = track.coverKey,
                                coverUri = track.coverUri,
                                modifier = Modifier.size(40.dp),
                                shape = RoundedCornerShape(8.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title + if (track.id == currentTrackId) " (Playing)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (track.id == currentTrackId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (track.lyricsLrc.isNotBlank()) {
                                FormatBadge(
                                    label = "HAS LRC",
                                    accent = MaterialTheme.colorScheme.tertiary,
                                    container = MaterialTheme.colorScheme.tertiaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun OpenAlbumCard(
    album: OpenAudioAlbumResult,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("open_album_${album.identifier}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackCoverArt(
                coverKey = "amber",
                coverUri = album.coverUrl,
                modifier = Modifier.size(60.dp),
                shape = RoundedCornerShape(12.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FormatBadge(label = album.licenseLabel)
                    if (album.year.isNotBlank()) {
                        Text(
                            text = album.year,
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Album,
                contentDescription = "View album tracks",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun OpenTrackRow(
    track: OpenAudioTrack,
    onDownload: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(14.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = String.format(java.util.Locale.US, "%02d", track.trackNumber),
                style = MonoTimeStyle,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(28.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${track.format} · ${track.bitrateLabel}",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (track.sizeBytes > 0L) {
                        Text(
                            text = "· ${FormatUtils.formatBytes(track.sizeBytes)}",
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (track.durationMs > 0L) {
                        Text(
                            text = "· ${FormatUtils.formatTime(track.durationMs)}",
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            IconButton(
                onClick = onDownload,
                modifier = Modifier.testTag("download_open_track_${track.trackNumber}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download ${track.title}",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTaskEntity,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FormatBadge(label = task.mediaType)
                        Text(
                            text = task.statusEnum.label,
                            style = MonoTimeStyle,
                            color = when (task.statusEnum) {
                                DownloadStatus.COMPLETED -> MaterialTheme.colorScheme.tertiary
                                DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (task.errorMessage != null) {
                        Text(
                            text = task.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (task.bytesDownloaded > 0L) {
                        Text(
                            text = if (task.totalBytes > 0L) {
                                "${FormatUtils.formatBytes(task.bytesDownloaded)} / ${FormatUtils.formatBytes(task.totalBytes)}"
                            } else {
                                FormatUtils.formatBytes(task.bytesDownloaded)
                            },
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (task.statusEnum == DownloadStatus.DOWNLOADING || task.statusEnum == DownloadStatus.QUEUED) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .clickable(onClick = onCancel)
                            .padding(8.dp),
                    )
                } else {
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove task",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (task.statusEnum == DownloadStatus.DOWNLOADING) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (task.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                )
            }
        }
    }
}
