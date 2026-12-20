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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AudioOutputStatus
import com.example.data.model.TrackEntity
import com.example.playback.ActivePlaybackState
import com.example.ui.components.AudioOutputBadge
import com.example.ui.components.FormatBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TrackCoverArt
import com.example.ui.components.TrackListRow
import com.example.ui.theme.MonoTimeStyle

private val MOOD_CHIPS = listOf("All", "Late Night", "Studio Focus", "Bass Lab", "Acoustic")

@Composable
fun HomeScreen(
    allTracks: List<TrackEntity>,
    recentlyPlayed: List<TrackEntity>,
    selectedMood: String,
    currentTrackId: Long?,
    playback: ActivePlaybackState,
    audioOutput: AudioOutputStatus,
    hasAudioPermission: Boolean,
    isScanningDevice: Boolean,
    onScanDeviceClick: () -> Unit,
    onSelectMood: (String) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>, Boolean) -> Unit,
    onShuffleAll: (List<TrackEntity>) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onMoreClick: (TrackEntity) -> Unit,
    onImportClick: () -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues,
) {
    val featured = remember(allTracks) {
        allTracks.firstOrNull { it.hasVideo } ?: allTracks.firstOrNull()
    }
    val localPhoneCount = remember(allTracks) {
        allTracks.count { it.sourceEnum == com.example.data.model.TrackSourceType.LOCAL_IMPORT }
    }
    val filteredTracks = remember(allTracks, selectedMood) {
        if (selectedMood == "All") allTracks
        else allTracks.filter { it.moodTag.equals(selectedMood, ignoreCase = true) }
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
    ) {
        // Header bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Resona",
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Offline Hi-Fi Studio",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onImportClick,
                        modifier = Modifier.testTag("home_import_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_import_media),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }

        // Live audio output chip
        item {
            AudioOutputBadge(status = audioOutput)
        }

        // Quick Local Music scan banner when phone songs haven't been loaded yet
        if (!hasAudioPermission || localPhoneCount == 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                            RoundedCornerShape(18.dp),
                        )
                        .clickable(enabled = !isScanningDevice, onClick = onScanDeviceClick)
                        .testTag("home_scan_device_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasAudioPermission) "Scan Phone Storage for Music" else "Detect All Songs on Your Phone",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (isScanningDevice) {
                                    "Scanning your device audio library…"
                                } else {
                                    "Auto-add MP3, FLAC, WAV & M4A tracks to Local Music"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = onScanDeviceClick,
                            enabled = !isScanningDevice,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("home_scan_device_btn"),
                        ) {
                            Text(if (isScanningDevice) "Scanning…" else "Scan")
                        }
                    }
                }
            }
        }

        // Hero Featured Card
        if (featured != null) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                HeroFeaturedCard(
                    track = featured,
                    onPlay = { onPlayTrack(featured, allTracks, false) },
                    onWatchVideo = { onPlayTrack(featured, allTracks, true) },
                    onShuffleAll = { onShuffleAll(allTracks) },
                )
            }
        }

        // Recently Played shelf
        if (recentlyPlayed.isNotEmpty()) {
            item {
                SectionHeader(title = "Recently Played", topPadding = 16.dp)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(recentlyPlayed, key = { "recent_${it.id}" }) { track ->
                        RecentTrackCard(
                            track = track,
                            isActive = track.id == currentTrackId,
                            onClick = { onPlayTrack(track, recentlyPlayed, false) },
                        )
                    }
                }
            }
        }

        // Mood filters
        item {
            SectionHeader(title = "Quick Moods", topPadding = 16.dp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MOOD_CHIPS) { mood ->
                    val selected = mood == selectedMood
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMood(mood) },
                        label = { Text(mood, style = MaterialTheme.typography.labelLarge) },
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
                        modifier = Modifier.testTag("mood_chip_${mood.lowercase().replace(" ", "_")}"),
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = if (selectedMood == "All") "Your Collection" else selectedMood,
                actionLabel = "Shuffle",
                onActionClick = { onShuffleAll(filteredTracks) },
                topPadding = 10.dp,
            )
        }

        items(filteredTracks, key = { "home_${it.id}" }) { track ->
            TrackListRow(
                track = track,
                isActive = track.id == currentTrackId,
                isPlaying = playback.isPlaying && track.id == currentTrackId,
                onPlayClick = { onPlayTrack(track, filteredTracks, false) },
                onFavoriteClick = { onToggleFavorite(track) },
                onMoreClick = { onMoreClick(track) },
            )
        }
    }
}

@Composable
private fun HeroFeaturedCard(
    track: TrackEntity,
    onPlay: () -> Unit,
    onWatchVideo: () -> Unit,
    onShuffleAll: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.surfaceContainer,
                        MaterialTheme.colorScheme.surfaceContainerLow,
                    )
                )
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                RoundedCornerShape(24.dp),
            )
            .clickable(onClick = onPlay)
            .padding(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrackCoverArt(
                    coverKey = track.coverKey,
                    coverUri = track.coverUri,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(92.dp),
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "FEATURED SESSION",
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${track.artist} · ${track.album}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FormatBadge(label = track.formatBadge)
                        if (track.lyricsLrc.isNotBlank()) {
                            FormatBadge(
                                label = "SYNCED LYRICS",
                                accent = MaterialTheme.colorScheme.secondary,
                                container = MaterialTheme.colorScheme.surfaceContainerHighest,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hero_play_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Listen Now", maxLines = 1)
                }
                if (track.hasVideo) {
                    OutlinedButton(
                        onClick = onWatchVideo,
                        shape = CircleShape,
                        modifier = Modifier.testTag("hero_video_button"),
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Video", maxLines = 1)
                    }
                } else {
                    OutlinedButton(
                        onClick = onShuffleAll,
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Shuffle")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentTrackCard(
    track: TrackEntity,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .width(136.dp)
            .border(
                1.dp,
                if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Color.Transparent,
                RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            TrackCoverArt(
                coverKey = track.coverKey,
                coverUri = track.coverUri,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
    }
}
