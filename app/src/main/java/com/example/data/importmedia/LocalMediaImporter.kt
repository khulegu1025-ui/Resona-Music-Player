package com.example.data.importmedia

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class LocalMediaImporter(private val context: Context) {

    suspend fun importAudioUri(uri: Uri): Result<TrackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            // Persist SAF read permission across app restarts
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }

            val displayName = resolveDisplayName(uri)
            val mimeType = context.contentResolver.getType(uri).orEmpty().lowercase()
            val retriever = MediaMetadataRetriever()
            var title = displayName.substringBeforeLast(".").ifBlank { "Imported Track" }
            var artist = "Local Artist"
            var album = "Imported Library"
            var durationMs = 0L
            var bitrateKbps = 320
            var coverUri: String? = null

            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it.trim() }
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val bps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull() ?: 0
                if (bps > 0) bitrateKbps = (bps / 1000).coerceAtLeast(64)

                // Extract embedded cover art to private storage so Glance & Coil load it reliably
                retriever.embeddedPicture?.let { artBytes ->
                    val coverFile = File(context.filesDir, "covers/cover_${System.currentTimeMillis()}.jpg")
                    coverFile.parentFile?.mkdirs()
                    FileOutputStream(coverFile).use { it.write(artBytes) }
                    coverUri = Uri.fromFile(coverFile).toString()
                }
            } finally {
                runCatching { retriever.release() }
            }

            val isVideo = mimeType.startsWith("video/") || displayName.endsWith(".mp4", ignoreCase = true)
            val formatBadge = when {
                isVideo -> "MP4"
                displayName.endsWith(".flac", true) || mimeType.contains("flac") -> "FLAC"
                displayName.endsWith(".wav", true) || mimeType.contains("wav") -> "WAV"
                displayName.endsWith(".m4a", true) || mimeType.contains("mp4") -> "M4A"
                displayName.endsWith(".ogg", true) || mimeType.contains("ogg") -> "OGG"
                else -> "MP3"
            }

            val coverKeys = listOf("amber", "midnight", "analog", "horizon")
            TrackEntity(
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs.coerceAtLeast(1_000L),
                audioUri = uri.toString(),
                videoUri = if (isVideo) uri.toString() else null,
                coverUri = coverUri,
                coverKey = coverKeys[(title.hashCode().and(Int.MAX_VALUE)) % coverKeys.size],
                sourceType = TrackSourceType.LOCAL_IMPORT.name,
                formatBadge = formatBadge,
                bitrateKbps = bitrateKbps,
                moodTag = "Studio Focus",
            )
        }
    }

    suspend fun copyCoverImageToPrivateStorage(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val coverDir = File(context.filesDir, "covers").apply { mkdirs() }
            val outFile = File(coverDir, "custom_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Could not open selected image.")
            Uri.fromFile(outFile).toString()
        }
    }

    suspend fun readTextFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Could not read selected lyrics file.")
        }
    }

    fun persistReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment ?: "Imported Track"
    }
}
