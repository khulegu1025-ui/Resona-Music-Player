package com.example.data.network

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

enum class LinkSourceKind(val label: String) {
    SPOTIFY("Spotify"),
    YOUTUBE_MUSIC("YouTube / YT Music"),
    DIRECT_AUDIO("Direct Audio"),
    DIRECT_VIDEO("Direct Video"),
    UNSUPPORTED("Web Link"),
}

data class ParsedMediaLink(
    val originalUrl: String,
    val sourceKind: LinkSourceKind,
    val title: String,
    val artist: String,
    val album: String,
    val thumbnailUrl: String?,
    val isDirectDownloadable: Boolean,
    val detectedFormat: String,
    val contentLengthBytes: Long = 0L,
    val complianceNote: String,
)

class OEmbedParserService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    suspend fun parseUrl(rawInput: String): Result<ParsedMediaLink> = withContext(Dispatchers.IO) {
        val url = rawInput.trim()
        if (url.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Paste a Spotify, YouTube Music, or direct MP3/MP4 URL."))
        }
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        val host = uri?.host?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https" || host.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a valid http:// or https:// URL."))
        }

        val pathLower = uri?.path?.lowercase().orEmpty()
        val directAudioExt = listOf(".mp3", ".m4a", ".wav", ".ogg", ".flac", ".aac").firstOrNull { pathLower.endsWith(it) }
        val directVideoExt = listOf(".mp4", ".webm", ".mkv").firstOrNull { pathLower.endsWith(it) }

        return@withContext runCatching {
            when {
                host.contains("spotify.com") -> fetchSpotifyOEmbed(url)
                host.contains("youtube.com") || host.contains("youtu.be") -> fetchYouTubeOEmbed(url)
                directAudioExt != null -> inspectDirectMedia(url, directAudioExt.removePrefix(".").uppercase(), isVideo = false)
                directVideoExt != null -> inspectDirectMedia(url, directVideoExt.removePrefix(".").uppercase(), isVideo = true)
                else -> probeContentType(url)
            }
        }
    }

    private fun fetchSpotifyOEmbed(url: String): ParsedMediaLink {
        val encoded = URLEncoder.encode(url, "UTF-8")
        val endpoint = "https://open.spotify.com/oembed?url=$encoded"
        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", "ResonaMusicPlayer/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Spotify metadata lookup returned HTTP ${response.code}.")
            }
            val body = response.body?.string().orEmpty()
            val json = JSONObject(body)
            val pathLower = Uri.parse(url).path?.lowercase().orEmpty()
            val contentKind = when {
                pathLower.contains("/playlist/") -> "Playlist"
                pathLower.contains("/album/") -> "Album"
                pathLower.contains("/episode/") -> "Episode"
                else -> "Track"
            }
            val rawTitle = json.optString("title").ifBlank { "Spotify $contentKind" }
            val parts = rawTitle.split(" - ", " – ", limit = 2)
            val title = parts.first().trim()
            val artist = if (parts.size > 1) parts[1].trim() else json.optString("author_name").ifBlank { "Spotify $contentKind" }
            val thumb = json.optString("thumbnail_url").takeIf { it.isNotBlank() }
            return ParsedMediaLink(
                originalUrl = url,
                sourceKind = LinkSourceKind.SPOTIFY,
                title = title,
                artist = artist,
                album = "Spotify $contentKind",
                thumbnailUrl = thumb,
                isDirectDownloadable = false,
                detectedFormat = "LINK",
                complianceNote = "Spotify encrypts all streams with DRM and prohibits downloading MP3 files through its Terms of Service. Only public metadata is available—save this $contentKind card and pair or match it with offline MP3/FLAC files on your phone, or use a direct royalty-free MP3/MP4 URL below.",
            )
        }
    }

    private fun fetchYouTubeOEmbed(url: String): ParsedMediaLink {
        val normalizedUrl = url.replace("music.youtube.com", "www.youtube.com")
        val encoded = URLEncoder.encode(normalizedUrl, "UTF-8")
        val endpoint = "https://www.youtube.com/oembed?url=$encoded&format=json"
        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", "ResonaMusicPlayer/1.0")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("YouTube metadata lookup returned HTTP ${response.code}.")
            }
            val body = response.body?.string().orEmpty()
            val json = JSONObject(body)
            val fullTitle = json.optString("title").ifBlank { "YouTube Track" }
            val author = json.optString("author_name").ifBlank { "YouTube Artist" }
            val thumb = json.optString("thumbnail_url").takeIf { it.isNotBlank() }
            val splitTitle = fullTitle.split(" - ", " – ", limit = 2)
            val cleanArtist = if (splitTitle.size > 1) splitTitle[0].trim() else author
            val cleanTitle = if (splitTitle.size > 1) splitTitle[1].trim() else fullTitle
            return ParsedMediaLink(
                originalUrl = url,
                sourceKind = LinkSourceKind.YOUTUBE_MUSIC,
                title = cleanTitle,
                artist = cleanArtist,
                album = "YouTube Metadata",
                thumbnailUrl = thumb,
                isDirectDownloadable = false,
                detectedFormat = "LINK",
                complianceNote = "Public YouTube metadata fetched via oEmbed. Stream extraction is blocked to honor platform Terms—save as a library card or attach your own offline MP3/MP4.",
            )
        }
    }

    private fun inspectDirectMedia(url: String, format: String, isVideo: Boolean): ParsedMediaLink {
        var length = 0L
        var contentType = ""
        runCatching {
            val head = Request.Builder().url(url).head().build()
            client.newCall(head).execute().use { res ->
                length = res.header("Content-Length")?.toLongOrNull() ?: 0L
                contentType = res.header("Content-Type").orEmpty()
            }
        }
        val segment = Uri.parse(url).lastPathSegment?.substringBefore("?")?.ifBlank { "Offline Track" } ?: "Offline Track"
        val cleanName = segment.substringBeforeLast(".")
            .replace(Regex("[_\\-]+"), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            .ifBlank { "Direct Media Track" }
        val isActuallyVideo = isVideo || contentType.startsWith("video/")
        return ParsedMediaLink(
            originalUrl = url,
            sourceKind = if (isActuallyVideo) LinkSourceKind.DIRECT_VIDEO else LinkSourceKind.DIRECT_AUDIO,
            title = cleanName,
            artist = Uri.parse(url).host?.removePrefix("www.") ?: "Direct Source",
            album = if (isActuallyVideo) "Offline Videos" else "Direct Downloads",
            thumbnailUrl = null,
            isDirectDownloadable = true,
            detectedFormat = format,
            contentLengthBytes = length,
            complianceNote = "Direct media URL verified. Download only audio/video you own or have permission to save offline.",
        )
    }

    private fun probeContentType(url: String): ParsedMediaLink {
        val head = Request.Builder().url(url).head().build()
        client.newCall(head).execute().use { res ->
            if (!res.isSuccessful) {
                throw IllegalStateException("Could not reach URL (HTTP ${res.code}).")
            }
            val type = res.header("Content-Type").orEmpty().lowercase()
            val length = res.header("Content-Length")?.toLongOrNull() ?: 0L
            return when {
                type.startsWith("audio/") -> inspectDirectMedia(
                    url,
                    type.substringAfter("audio/").substringBefore(";").uppercase().take(4),
                    isVideo = false,
                ).copy(contentLengthBytes = length)
                type.startsWith("video/") -> inspectDirectMedia(
                    url,
                    "MP4",
                    isVideo = true,
                ).copy(contentLengthBytes = length)
                else -> throw IllegalArgumentException(
                    "Unsupported link type. Paste a Spotify track, YouTube/YouTube Music URL, or direct MP3/M4A/WAV/MP4 link."
                )
            }
        }
    }
}
