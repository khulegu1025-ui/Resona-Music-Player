package com.example.data.network

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.data.local.DownloadTaskDao
import com.example.data.local.TrackDao
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class MediaDownloadManager(
    private val context: Context,
    private val downloadTaskDao: DownloadTaskDao,
    private val trackDao: TrackDao,
    private val lyricsLookupService: LyricsLookupService? = null,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    fun enqueueDownload(
        parsed: ParsedMediaLink,
        requestedFormat: String,
        autoFetchLyrics: Boolean = false,
        onComplete: (Result<TrackEntity>) -> Unit = {},
    ) {
        scope.launch {
            val safeName = sanitizeFileName(parsed.title)
            val ext = resolveExtension(requestedFormat)
            val fileName = "${safeName}_${System.currentTimeMillis()}.$ext"
            val taskId = downloadTaskDao.insertTask(
                DownloadTaskEntity(
                    title = parsed.title,
                    artist = parsed.artist,
                    sourceUrl = parsed.originalUrl,
                    targetFileName = fileName,
                    mediaType = ext.uppercase(),
                    coverUri = parsed.thumbnailUrl,
                    totalBytes = parsed.contentLengthBytes,
                    status = DownloadStatus.QUEUED.name,
                )
            )
            val job = launch {
                performDownload(taskId, parsed, fileName, ext, autoFetchLyrics, onComplete)
            }
            activeJobs[taskId] = job
            job.invokeOnCompletion { activeJobs.remove(taskId) }
        }
    }

    fun enqueueBatchDownload(
        items: List<ParsedMediaLink>,
        preferredFormat: String,
        autoFetchLyrics: Boolean = false,
        onTrackSaved: (index: Int, track: TrackEntity) -> Unit = { _, _ -> },
        onProgressBatch: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ) {
        if (items.isEmpty()) return
        // Download sequentially in exact playlist/track order so order is preserved
        scope.launch {
            val total = items.size
            // Pre-insert queued tasks in order so the user sees the full queue right away
            val taskEntries = items.mapIndexed { idx, item ->
                val fmt = item.detectedFormat.takeIf {
                    it.lowercase() in listOf("mp3", "m4a", "wav", "ogg", "flac", "mp4")
                } ?: preferredFormat
                val ext = resolveExtension(fmt)
                val fileName = "${String.format(java.util.Locale.US, "%02d", idx + 1)}_${sanitizeFileName(item.title)}_${System.currentTimeMillis()}.$ext"
                val taskId = downloadTaskDao.insertTask(
                    DownloadTaskEntity(
                        title = "${idx + 1}. ${item.title}",
                        artist = item.artist,
                        sourceUrl = item.originalUrl,
                        targetFileName = fileName,
                        mediaType = ext.uppercase(),
                        coverUri = item.thumbnailUrl,
                        totalBytes = item.contentLengthBytes,
                        status = DownloadStatus.QUEUED.name,
                    )
                )
                Triple(taskId, fileName, ext)
            }

            var finished = 0
            items.forEachIndexed { idx, item ->
                val (taskId, fileName, ext) = taskEntries[idx]
                val trackJob = launch {
                    performDownload(taskId, item, fileName, ext, autoFetchLyrics) { res ->
                        res.onSuccess { saved -> onTrackSaved(idx, saved) }
                    }
                }
                activeJobs[taskId] = trackJob
                trackJob.join()
                activeJobs.remove(taskId)
                finished++
                onProgressBatch(finished, total)
            }
        }
    }

    private fun sanitizeFileName(raw: String): String = raw
        .replace(Regex("[^a-zA-Z0-9._\\- ]"), "")
        .trim()
        .replace(" ", "_")
        .ifBlank { "resona_track" }
        .take(48)

    private fun resolveExtension(requestedFormat: String): String =
        requestedFormat.lowercase().takeIf { it in listOf("mp3", "m4a", "wav", "ogg", "flac", "mp4") } ?: "mp3"

    fun cancelDownload(taskId: Long) {
        activeJobs[taskId]?.cancel()
        scope.launch {
            downloadTaskDao.updateProgress(
                taskId = taskId,
                status = DownloadStatus.CANCELLED.name,
                progress = 0,
                bytes = 0L,
                total = 0L,
                error = "Cancelled by user",
            )
        }
    }

    fun removeTask(taskId: Long) {
        activeJobs[taskId]?.cancel()
        scope.launch { downloadTaskDao.deleteTaskById(taskId) }
    }

    private suspend fun performDownload(
        taskId: Long,
        parsed: ParsedMediaLink,
        fileName: String,
        ext: String,
        autoFetchLyrics: Boolean,
        onComplete: (Result<TrackEntity>) -> Unit,
    ) {
        val dir = File(context.filesDir, "offline_media").apply { mkdirs() }
        val targetFile = File(dir, fileName)
        try {
            downloadTaskDao.updateProgress(taskId, DownloadStatus.DOWNLOADING.name, 2, 0L, parsed.contentLengthBytes)
            val request = Request.Builder()
                .url(parsed.originalUrl)
                .header("User-Agent", "ResonaMusicPlayer/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Server returned HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty response body")
                val total = body.contentLength().takeIf { it > 0L } ?: parsed.contentLengthBytes
                var downloaded = 0L
                var lastReported = -1
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 99) else 50
                            if (percent != lastReported) {
                                lastReported = percent
                                downloadTaskDao.updateProgress(
                                    taskId,
                                    DownloadStatus.DOWNLOADING.name,
                                    percent,
                                    downloaded,
                                    total,
                                )
                            }
                        }
                    }
                }
                downloadTaskDao.updateProgress(
                    taskId,
                    DownloadStatus.COMPLETED.name,
                    100,
                    downloaded,
                    downloaded.coerceAtLeast(total),
                )
            }

            // Extract duration & metadata from downloaded local file
            val retriever = MediaMetadataRetriever()
            var durationMs = 0L
            var bitrateKbps = 256
            runCatching {
                retriever.setDataSource(targetFile.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val bps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
                if (bps > 0) bitrateKbps = (bps / 1000).coerceAtLeast(64)
            }
            runCatching { retriever.release() }

            val isVideo = ext == "mp4" || parsed.sourceKind == LinkSourceKind.DIRECT_VIDEO
            // Optionally auto-fetch synced lyrics from LRCLIB
            val fetchedLyrics = if (autoFetchLyrics && lyricsLookupService != null && !isVideo) {
                lyricsLookupService.fetchLyrics(
                    title = parsed.title,
                    artist = parsed.artist,
                    album = parsed.album,
                    durationMs = durationMs,
                ).getOrNull()?.bestText.orEmpty()
            } else {
                ""
            }

            val localUri = Uri.fromFile(targetFile).toString()
            val newTrack = TrackEntity(
                title = parsed.title,
                artist = parsed.artist,
                album = parsed.album,
                durationMs = durationMs.coerceAtLeast(1_000L),
                audioUri = localUri,
                videoUri = if (isVideo) localUri else null,
                coverUri = parsed.thumbnailUrl,
                coverKey = if (isVideo) "midnight" else "analog",
                sourceType = TrackSourceType.DIRECT_DOWNLOAD.name,
                sourceUrl = parsed.originalUrl,
                formatBadge = ext.uppercase(),
                bitrateKbps = bitrateKbps,
                lyricsLrc = fetchedLyrics,
                moodTag = "Offline DL",
            )
            val id = trackDao.insertTrack(newTrack)
            onComplete(Result.success(newTrack.copy(id = id)))
        } catch (ce: CancellationException) {
            runCatching { targetFile.delete() }
            throw ce
        } catch (e: Exception) {
            runCatching { targetFile.delete() }
            downloadTaskDao.updateProgress(
                taskId,
                DownloadStatus.FAILED.name,
                0,
                0L,
                parsed.contentLengthBytes,
                e.message ?: "Download failed",
            )
            onComplete(Result.failure(e))
        }
    }
}
