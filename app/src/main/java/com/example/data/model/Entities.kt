package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TrackSourceType(val displayLabel: String) {
    BUNDLED("Studio"),
    LOCAL_IMPORT("Local"),
    DIRECT_DOWNLOAD("Offline DL"),
    LINK_BOOKMARK("Link Card"),
}

enum class DownloadStatus(val label: String) {
    QUEUED("Queued"),
    DOWNLOADING("Downloading"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled"),
}

enum class RepeatModeState(val label: String) {
    OFF("Off"),
    ALL("All"),
    ONE("One"),
}

enum class AudioOutputKind(val label: String) {
    SPEAKER("Device Speaker"),
    WIRED("Wired Headphones"),
    BLUETOOTH("Bluetooth Audio"),
    USB("USB Audio"),
}

data class AudioOutputStatus(
    val kind: AudioOutputKind = AudioOutputKind.SPEAKER,
    val deviceName: String = "Device Speaker",
)

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val audioUri: String,
    val videoUri: String? = null,
    val coverUri: String? = null,
    val coverKey: String = "amber",
    val lyricsLrc: String = "",
    val sourceType: String = TrackSourceType.BUNDLED.name,
    val sourceUrl: String? = null,
    val formatBadge: String = "MP3",
    val bitrateKbps: Int = 320,
    val moodTag: String = "Studio Focus",
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val sourceEnum: TrackSourceType
        get() = runCatching { TrackSourceType.valueOf(sourceType) }.getOrDefault(TrackSourceType.LOCAL_IMPORT)

    val isPlayableOffline: Boolean
        get() = audioUri.isNotBlank() && sourceEnum != TrackSourceType.LINK_BOOKMARK

    val hasVideo: Boolean
        get() = !videoUri.isNullOrBlank()
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val coverKey: String = "amber",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    indices = [Index("trackId")],
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackId: Long,
    val position: Int = 0,
)

@Entity(tableName = "eq_presets")
data class EqualizerPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val bandLevelsCsv: String,
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val isBuiltIn: Boolean = false,
) {
    fun parsedBandsMb(): List<Int> =
        bandLevelsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
            .ifEmpty { listOf(0, 0, 0, 0, 0) }
}

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val sourceUrl: String,
    val targetFileName: String,
    val mediaType: String = "MP3",
    val coverUri: String? = null,
    val progressPercent: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val status: String = DownloadStatus.QUEUED.name,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val statusEnum: DownloadStatus
        get() = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED)
}

data class LyricLine(
    val timestampMs: Long,
    val text: String,
)

object LrcParser {
    private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")

    fun parse(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()
        val parsed = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { raw ->
            val match = lineRegex.find(raw.trim()) ?: return@forEach
            val minutes = match.groupValues[1].toLongOrNull() ?: return@forEach
            val seconds = match.groupValues[2].toLongOrNull() ?: return@forEach
            val fracRaw = match.groupValues[3]
            val millis = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> (fracRaw.take(3).toLongOrNull() ?: 0L)
            }
            val text = match.groupValues[4].trim()
            if (text.isNotEmpty()) {
                parsed.add(LyricLine(minutes * 60_000L + seconds * 1_000L + millis, text))
            }
        }
        return parsed.sortedBy { it.timestampMs }
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = 0
        for (i in lines.indices) {
            if (lines[i].timestampMs <= positionMs + 150L) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}

object FormatUtils {
    fun formatTime(ms: Long): String {
        if (ms <= 0L) return "0:00"
        val totalSeconds = ms / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%d:%02d".format(minutes, seconds)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) "%.1f MB".format(mb) else "%.0f KB".format(kb)
    }

    fun formatDb(millibels: Int): String {
        val db = millibels / 100.0
        return if (db > 0) "+%.1f".format(db) else "%.1f".format(db)
    }

    fun formatHz(hz: Int): String =
        if (hz >= 1000) "${hz / 1000}kHz" else "${hz}Hz"
}
