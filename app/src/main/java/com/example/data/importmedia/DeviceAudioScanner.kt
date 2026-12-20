package com.example.data.importmedia

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DeviceScanResult(
    val totalFound: Int,
    val addedTracks: Int,
    val alreadyInLibrary: Int,
    val scannedTracks: List<TrackEntity>,
)

object AudioPermissionHelper {
    val requiredAudioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, requiredAudioPermission) ==
            PackageManager.PERMISSION_GRANTED
}

class DeviceAudioScanner(private val context: Context) {

    suspend fun scanAllDeviceAudio(
        includeShortClips: Boolean = false,
    ): Result<List<TrackEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!AudioPermissionHelper.hasAudioPermission(context)) {
                throw SecurityException("Audio library permission is required to detect songs on your phone.")
            }

            val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.IS_MUSIC,
            )

            // Include IS_MUSIC != 0 or audio files longer than 15 seconds (many downloaded MP3s lack IS_MUSIC flag)
            val selection = if (includeShortClips) {
                "${MediaStore.Audio.Media.SIZE} > 0"
            } else {
                "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 15000) AND ${MediaStore.Audio.Media.DURATION} >= 3000"
            }

            val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            val albumArtBase = Uri.parse("content://media/external/audio/albumart")
            val coverKeys = listOf("amber", "midnight", "analog", "horizon")
            val results = mutableListOf<TrackEntity>()

            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val displayName = cursor.getString(displayNameCol).orEmpty()
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val title = rawTitle.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: displayName.substringBeforeLast(".").ifBlank { "Track $id" }

                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = rawArtist.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Unknown Artist"

                    val rawAlbum = cursor.getString(albumCol).orEmpty()
                    val album = rawAlbum.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: "Phone Storage"

                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    val mime = cursor.getString(mimeCol).orEmpty().lowercase()
                    val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val addedSec = cursor.getLong(dateAddedCol).coerceAtLeast(0L)
                    val addedMs = if (addedSec > 0L) addedSec * 1000L else System.currentTimeMillis()

                    val formatBadge = when {
                        displayName.endsWith(".flac", true) || mime.contains("flac") -> "FLAC"
                        displayName.endsWith(".wav", true) || mime.contains("wav") -> "WAV"
                        displayName.endsWith(".m4a", true) || mime.contains("mp4") || mime.contains("aac") -> "M4A"
                        displayName.endsWith(".ogg", true) || mime.contains("ogg") -> "OGG"
                        displayName.endsWith(".opus", true) || mime.contains("opus") -> "OPUS"
                        else -> "MP3"
                    }

                    // Estimate bitrate accurately when file size and duration are available
                    val bitrateKbps = if (durationMs > 1_000L && sizeBytes > 0L) {
                        (((sizeBytes * 8L) / durationMs)).toInt().coerceIn(64, 2400)
                    } else 320

                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBase, albumId).toString()
                    } else null

                    results.add(
                        TrackEntity(
                            title = title.trim(),
                            artist = artist.trim(),
                            album = album.trim(),
                            durationMs = durationMs.coerceAtLeast(1_000L),
                            audioUri = contentUri.toString(),
                            coverUri = artUri,
                            coverKey = coverKeys[(title.hashCode() and Int.MAX_VALUE) % coverKeys.size],
                            sourceType = TrackSourceType.LOCAL_IMPORT.name,
                            formatBadge = formatBadge,
                            bitrateKbps = bitrateKbps,
                            moodTag = "Phone Music",
                            addedAt = addedMs,
                        )
                    )
                }
            }
            results
        }
    }
}
