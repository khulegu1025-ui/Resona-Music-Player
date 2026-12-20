package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.RepeatModeState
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
    val bluetoothAutoResume: Boolean = true,
    val bluetoothAutoPause: Boolean = true,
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
        val BT_AUTO_RESUME = booleanPreferencesKey("bt_auto_resume")
        val BT_AUTO_PAUSE = booleanPreferencesKey("bt_auto_pause")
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
            bluetoothAutoResume = prefs[Keys.BT_AUTO_RESUME] ?: true,
            bluetoothAutoPause = prefs[Keys.BT_AUTO_PAUSE] ?: true,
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

    suspend fun setBluetoothAutoResume(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.BT_AUTO_RESUME] = enabled }
    }

    suspend fun setBluetoothAutoPause(enabled: Boolean) {
        context.resonaDataStore.edit { it[Keys.BT_AUTO_PAUSE] = enabled }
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
