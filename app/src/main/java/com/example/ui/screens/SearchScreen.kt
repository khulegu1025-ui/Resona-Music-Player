package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.FormatUtils
import com.example.data.model.TrackEntity
import com.example.data.network.ParsedMediaLink
import com.example.playback.ActivePlaybackState
import com.example.ui.components.FormatBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.TrackListRow
import com.example.ui.theme.MonoTimeStyle
import com.example.ui.viewmodel.LinkParseUiState

@Composable
fun SearchScreen(
    allTracks: List<TrackEntity>,
    downloads: List<DownloadTaskEntity>,
    searchQuery: String,
    linkParseState: LinkParseUiState,
    currentTrackId: Long?,
    playback: ActivePlaybackState,
    onSearchQueryChange: (String) -> Unit,
    onParseLink: (String) -> Unit,
    onClearLinkState: () -> Unit,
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
    var linkInput by remember { mutableStateOf("") }
    var selectedFormat by remember { mutableStateOf("MP3") }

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
                    text = "Search & Parse",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Search offline library, lyrics, or fetch link metadata",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Local search bar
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

        // Local matches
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
        }

        // Link Parser & Compliant Offline Downloader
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

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { onParseLink(linkInput) },
                            enabled = linkInput.isNotBlank() && linkParseState !is LinkParseUiState.Loading,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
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
                                                if (hasBatch) "Download All (${parsed.batchItems.size})"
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

        // Downloads Queue
        if (downloads.isNotEmpty()) {
            item {
                SectionHeader(title = "Downloads", topPadding = 6.dp)
            }
            items(downloads, key = { "dl_${it.id}" }) { task ->
                DownloadTaskCard(
                    task = task,
                    onCancel = { onCancelDownload(task.id) },
                    onRemove = { onRemoveDownload(task.id) },
                )
            }
        }

        // Quick hint chips when search is empty
        if (searchQuery.isBlank() && downloads.isEmpty()) {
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
