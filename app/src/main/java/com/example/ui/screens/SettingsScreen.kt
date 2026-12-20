package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.UserPreferences
import com.example.data.model.AudioOutputStatus
import com.example.ui.components.AudioOutputBadge
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MonoTimeStyle

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    audioOutput: AudioOutputStatus,
    onBack: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onBluetoothAutoPauseChange: (Boolean) -> Unit,
    onBluetoothAutoResumeChange: (Boolean) -> Unit,
    onSmoothTransitionsChange: (Boolean) -> Unit,
    onTransitionDurationChange: (Int) -> Unit,
    onSkipSilenceChange: (Boolean) -> Unit,
    onAutoNormalizeVolumeChange: (Boolean) -> Unit,
    bottomPadding: PaddingValues,
) {
    BackHandler(onBack = onBack)

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_screen"),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_btn"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Theme selection
        item {
            SettingsCard(title = "Appearance", icon = Icons.Rounded.Palette) {
                Text(
                    text = "Default studio look is Deep Obsidian with Warm Amber.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label, maxLines = 1) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        // Playback & Smart Audio transitions
        item {
            SettingsCard(title = "Playback & Smart Audio", icon = Icons.Rounded.AutoAwesome) {
                SettingsToggleRow(
                    title = "Smooth song transitions",
                    subtitle = "Softly fade out the ending track and fade in the next song.",
                    checked = prefs.smoothTransitionsEnabled,
                    onCheckedChange = onSmoothTransitionsChange,
                    tag = "smooth_transitions_switch",
                )
                if (prefs.smoothTransitionsEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Transition length",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1000 to "1s", 2000 to "2s", 3000 to "3s", 4000 to "4s").forEach { (ms, label) ->
                            FilterChip(
                                selected = prefs.transitionDurationMs == ms,
                                onClick = { onTransitionDurationChange(ms) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("transition_duration_$label"),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Cut silent sections",
                    subtitle = "Skips quiet gaps and trims trailing dead air before jumping to the next song.",
                    checked = prefs.skipSilenceEnabled,
                    onCheckedChange = onSkipSilenceChange,
                    tag = "skip_silence_switch",
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Auto volume normalization",
                    subtitle = "Analyzes track loudness and boosts quiet songs smoothly up to a normal level without clipping.",
                    checked = prefs.autoNormalizeVolume,
                    onCheckedChange = onAutoNormalizeVolumeChange,
                    tag = "auto_normalize_switch",
                )
            }
        }

        // Bluetooth & Audio routing
        item {
            SettingsCard(title = "Bluetooth & Output", icon = Icons.Rounded.BluetoothAudio) {
                AudioOutputBadge(status = audioOutput)
                Spacer(modifier = Modifier.height(12.dp))
                SettingsToggleRow(
                    title = "Auto-pause on disconnect",
                    subtitle = "Pause instantly when Bluetooth or wired headphones unplug.",
                    checked = prefs.bluetoothAutoPause,
                    onCheckedChange = onBluetoothAutoPauseChange,
                    tag = "bt_auto_pause_switch",
                )
                Spacer(modifier = Modifier.height(8.dp))
                SettingsToggleRow(
                    title = "Auto-resume on reconnect",
                    subtitle = "Resume playback when headphones reconnect after an auto-pause.",
                    checked = prefs.bluetoothAutoResume,
                    onCheckedChange = onBluetoothAutoResumeChange,
                    tag = "bt_auto_resume_switch",
                )
            }
        }

        // Home Screen Widget Info
        item {
            SettingsCard(title = "Home Screen Widget", icon = Icons.Rounded.Widgets) {
                Text(
                    text = "Long-press your Android home screen → Widgets → Resona to add the responsive playback widget with album art, Previous/Play-Pause/Next controls, and one-tap track details.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Privacy & Compliance
        item {
            SettingsCard(title = "Offline Privacy & Compliance", icon = Icons.Rounded.Shield) {
                Text(
                    text = "• Audio-only permission (READ_MEDIA_AUDIO) scans local songs on your phone — no broad photo/video storage permissions.\n" +
                        "• Link parser uses public Spotify/YouTube oEmbed metadata endpoints.\n" +
                        "• Direct offline downloads work only with copyright-permissive HTTP(S) MP3/MP4 URLs (Spotify DRM streams cannot be ripped).\n" +
                        "• All tracks, playlists, lyrics, and EQ profiles live locally on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "RESONA v1.0 · MEDIA3 + ROOM + GLANCE",
                    style = MonoTimeStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}
