package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RepeatModeState
import com.example.playback.ReverbPresetOption
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.resonaDataStore by preferencesDataStore(name = "resona_prefs")

data class UserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.OBSIDIAN,
    val eqEnabled: Boolean = true,
    val activePresetName: String = "Flat",
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val preampGainMb: Int = 0,
    val reverbPreset: ReverbPresetOption = ReverbPresetOption.NONE,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val channelBalance: Float = 0f,
    val bluetoothAutoResume: Boolean = true,
    val bluetoothAutoPause: Boolean = true,
    val smoothTransitionsEnabled: Boolean = true,
    val transitionDurationMs: Int = 2000,
    val skipSilenceEnabled: Boolean = true,
    val autoNormalizeVolume: Boolean = true,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.ALL,
    val lastTrackId: Long = -1L,
    val lastTrackPositionMs: Long = 0L,
)

data class WidgetSnapshot(
    val trackId: Long = -1L,
    val title: String = "Amber Echoes",
    val artist: String = "Resona Studio",
    val album: String = "Obsidian Sessions",
    val coverKey: String = "amber",
    val coverUri: String = "",
    val isPlaying: Boolean = false,
    val hasVideo: Boolean = false,
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val ACTIVE_PRESET = stringPreferencesKey("active_preset")
        val BAND_LEVELS = stringPreferencesKey("band_levels_mb")
        val BASS_BOOST = intPreferencesKey("bass_boost")
        val VIRTUALIZER = intPreferencesKey("virtualizer")
        val PREAMP_GAIN = intPreferencesKey("preamp_gain_mb")
        val REVERB_PRESET = stringPreferencesKey("reverb_preset")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PLAYBACK_PITCH = floatPreferencesKey("playback_pitch")
        val CHANNEL_BALANCE = floatPreferencesKey("channel_balance")
        val BT_AUTO_RESUME = booleanPreferencesKey("bt_auto_resume")
        val BT_AUTO_PAUSE = booleanPreferencesKey("bt_auto_pause")
        val SMOOTH_TRANSITIONS = booleanPreferencesKey("smooth_transitions")
        val TRANSITION_DURATION_MS = intPreferencesKey("transition_duration_ms")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")
        val AUTO_NORMALIZE_VOLUME = booleanPreferencesKey("auto_normalize_volume")
        val SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val LAST_TRACK_ID = longPreferencesKey("last_track_id")
        val LAST_POS_MS = longPreferencesKey("last_pos_ms")

        val WIDGET_TRACK_ID = longPreferencesKey("widget_track_id")
        val WIDGET_TITLE = stringPreferencesKey("widget_title")
        val WIDGET_ARTIST = stringPreferencesKey("widget_artist")
        val WIDGET_ALBUM = stringPreferencesKey("widget_album")
        val WIDGET_COVER_KEY = stringPreferencesKey("widget_cover_key")
        val WIDGET_COVER_URI = stringPreferencesKey("widget_cover_uri")
        val WIDGET_IS_PLAYING = booleanPreferencesKey("widget_is_playing")
        val WIDGET_HAS_VIDEO = booleanPreferencesKey("widget_has_video")
    }

    val userPreferences: Flow<UserPreferences> = context.resonaDataStore.data.map { prefs ->
        val theme = runCatching {
            AppThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: AppThemeMode.OBSIDIAN.name)
        }.getOrDefault(AppThemeMode.OBSIDIAN)
        val repeat = runCatching {
            RepeatModeState.valueOf(prefs[Keys.REPEAT_MODE] ?: RepeatModeState.ALL.name)
        }.getOrDefault(RepeatModeState.ALL)
        val reverb = runCatching {
            ReverbPresetOption.valueOf(prefs[Keys.REVERB_PRESET] ?: ReverbPresetOption.NONE.name)
        }.getOrDefault(ReverbPresetOption.NONE)
        val bands = (prefs[Keys.BAND_LEVELS] ?: "0,0,0,0,0")
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .ifEmpty { listOf(0, 0, 0, 0, 0) }
        UserPreferences(
            themeMode = theme,
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: true,
            activePresetName = prefs[Keys.ACTIVE_PRESET] ?: "Flat",
            bandLevelsMb = bands,
            bassBoost = prefs[Keys.BASS_BOOST] ?: 0,
            virtualizer = prefs[Keys.VIRTUALIZER] ?: 0,
            preampGainMb = prefs[Keys.PREAMP_GAIN] ?: 0,
            reverbPreset = reverb,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            playbackPitch = prefs[Keys.PLAYBACK_PITCH] ?: 1.0f,
            channelBalance = prefs[Keys.CHANNEL_BALANCE] ?: 0f,
            bluetoothAutoResume = prefs[Keys.BT_AUTO_RESUME] ?: true,
            bluetoothAutoPause = prefs[Keys.BT_AUTO_PAUSE] ?: true,
            smoothTransitionsEnabled = prefs[Keys.SMOOTH_TRANSITIONS] ?: true,
            transitionDurationMs = prefs[Keys.TRANSITION_DURATION_MS] ?: 2000,
            skipSilenceEnabled = prefs[Keys.SKIP_SILENCE] ?: true,
            autoNormalizeVolume = prefs[Keys.AUTO_NORMALIZE_VOLUME] ?: true,
            shuffleEnabled = prefs[Keys.SHUFFLE] ?: false,
            repeatMode = repeat,
            lastTrackId = prefs[Keys.LAST_TRACK_ID] ?: -1L,
            lastTrackPositionMs = prefs[Keys.LAST_POS_MS] ?: 0L,
        )
    }

    val widgetSnapshot: Flow<WidgetSnapshot> = context.resonaDataStore.data.map { prefs ->
        WidgetSnapshot(
            trackId = prefs[Keys.WIDGET_TRACK_ID] ?: -1L,
            title = prefs[Keys.WIDGET_TITLE] ?: "Amber Echoes",
            artist = prefs[Keys.WIDGET_ARTIST] ?: "Resona Studio",
            album = prefs[Keys.WIDGET_ALBUM] ?: "Obsidian Sessions",
            coverKey = prefs[Keys.WIDGET_COVER_KEY] ?: "amber",
            coverUri = prefs[Keys.WIDGET_COVER_URI] ?: "",
            isPlaying = prefs[Keys.WIDGET_IS_PLAYING] ?: false,
            hasVideo = prefs[Keys.WIDGET_HAS_VIDEO] ?: false,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.resonaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setEqEnabled(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    suspend fun saveEqState(
        presetName: String,
        bandLevelsMb: List<Int>,
        bassBoost: Int,
        virtualizer: Int,
    ) {
        context.resonaDataStore.edit {
            it[Keys.ACTIVE_PRESET] = presetName
            it[Keys.BAND_LEVELS] = bandLevelsMb.joinToString(",")
            it[Keys.BASS_BOOST] = bassBoost.coerceIn(0, 1000)
            it[Keys.VIRTUALIZER] = virtualizer.coerceIn(0, 1000)
        }
    }

    suspend fun setPreampGain(gainMb: Int) {
        context.resonaDataStore.edit { it[Keys.PREAMP_GAIN] = gainMb.coerceIn(0, 1200) }
    }

    suspend fun setReverbPreset(preset: ReverbPresetOption) {
        context.resonaDataStore.edit { it[Keys.REVERB_PRESET] = preset.name }
    }

    suspend fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        context.resonaDataStore.edit {
            it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f)
            it[Keys.PLAYBACK_PITCH] = pitch.coerceIn(0.75f, 1.25f)
        }
    }

    suspend fun setChannelBalance(balance: Float) {
        context.resonaDataStore.edit { it[Keys.CHANNEL_BALANCE] = balance.coerceIn(-1f, 1f) }
    }

    suspend fun setBluetoothAutoResume(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.BT_AUTO_RESUME] = enabled }
    }

    suspend fun setBluetoothAutoPause(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.BT_AUTO_PAUSE] = enabled }
    }

    suspend fun setSmoothTransitionsEnabled(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.SMOOTH_TRANSITIONS] = enabled }
    }

    suspend fun setTransitionDurationMs(durationMs: Int) {
        context.resonaDataStore.edit { it[Keys.TRANSITION_DURATION_MS] = durationMs.coerceIn(500, 5000) }
    }

    suspend fun setSkipSilenceEnabled(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.SKIP_SILENCE] = enabled }
    }

    suspend fun setAutoNormalizeVolume(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.AUTO_NORMALIZE_VOLUME] = enabled }
    }

    suspend fun setShuffle(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeState) {
        context.resonaDataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun saveLastPlayback(trackId: Long, positionMs: Long) {
        context.resonaDataStore.edit {
            it[Keys.LAST_TRACK_ID] = trackId
            it[Keys.LAST_POS_MS] = positionMs
        }
    }

    suspend fun saveWidgetSnapshot(snapshot: WidgetSnapshot) {
        context.resonaDataStore.edit {
            it[Keys.WIDGET_TRACK_ID] = snapshot.trackId
            it[Keys.WIDGET_TITLE] = snapshot.title
            it[Keys.WIDGET_ARTIST] = snapshot.artist
            it[Keys.WIDGET_ALBUM] = snapshot.album
            it[Keys.WIDGET_COVER_KEY] = snapshot.coverKey
            it[Keys.WIDGET_COVER_URI] = snapshot.coverUri
            it[Keys.WIDGET_IS_PLAYING] = snapshot.isPlaying
            it[Keys.WIDGET_HAS_VIDEO] = snapshot.hasVideo
        }
    }
}
