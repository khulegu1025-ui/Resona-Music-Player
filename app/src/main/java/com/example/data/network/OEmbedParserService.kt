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
    M3U_PLAYLIST("M3U Playlist"),
    RSS_FEED("Audio RSS Feed"),
    BATCH_URLS("Batch Links"),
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
    val batchItems: List<ParsedMediaLink> = emptyList(),
)

class OEmbedParserService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    suspend fun parseUrl(rawInput: String): Result<ParsedMediaLink> = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Paste a direct MP3/MP4 URL, multiple URLs (one per line), an .m3u playlist, RSS feed, or Spotify/YouTube link.")
            )
        }

        // Check for multi-line batch URL paste first
        val lines = trimmed.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
            .toList()

        if (lines.size > 1) {
            val batch = lines.take(50).mapIndexed { idx, line ->
                val ext = detectExtension(line) ?: "MP3"
                val isVid = ext == "MP4" || ext == "WEBM"
                val name = cleanFileName(line, "Track ${idx + 1}")
                ParsedMediaLink(
                    originalUrl = line,
                    sourceKind = if (isVid) LinkSourceKind.DIRECT_VIDEO else LinkSourceKind.DIRECT_AUDIO,
                    title = name,
                    artist = Uri.parse(line).host?.removePrefix("www.") ?: "Direct Source",
                    album = "Batch Import",
                    thumbnailUrl = null,
                    isDirectDownloadable = true,
                    detectedFormat = ext,
                    complianceNote = "Direct media URL queued in batch.",
                )
            }
            return@withContext Result.success(
                ParsedMediaLink(
                    originalUrl = lines.first(),
                    sourceKind = LinkSourceKind.BATCH_URLS,
                    title = "Batch List (${batch.size} files)",
                    artist = "${batch.size} direct media URLs detected",
                    album = "Batch Import",
                    thumbnailUrl = null,
                    isDirectDownloadable = true,
                    detectedFormat = "BATCH",
                    complianceNote = "Ready to download all ${batch.size} direct URLs into your offline Local Music library.",
                    batchItems = batch,
                )
            )
        }

        val url = lines.firstOrNull() ?: trimmed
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
                pathLower.endsWith(".m3u") || pathLower.endsWith(".m3u8") -> parseM3uPlaylist(url)
                pathLower.endsWith(".rss") || pathLower.endsWith(".xml") -> parseRssAudioFeed(url)
                directAudioExt != null -> inspectDirectMedia(url, directAudioExt.removePrefix(".").uppercase(), isVideo = false)
                directVideoExt != null -> inspectDirectMedia(url, directVideoExt.removePrefix(".").uppercase(), isVideo = true)
                else -> probeContentType(url)
            }
        }
    }

    private fun parseM3uPlaylist(url: String): ParsedMediaLink {
        val request = Request.Builder().url(url).header("User-Agent", "ResonaMusicPlayer/1.0").build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Could not load M3U playlist (HTTP ${res.code}).")
            val body = res.body?.string().orEmpty()
            val items = mutableListOf<ParsedMediaLink>()
            var pendingTitle: String? = null
            var pendingArtist: String? = null

            body.lineSequence().forEach { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val meta = line.substringAfter(",", "").trim()
                        val parts = meta.split(" - ", " – ", limit = 2)
                        if (parts.size == 2) {
                            pendingArtist = parts[0].trim()
                            pendingTitle = parts[1].trim()
                        } else if (meta.isNotBlank()) {
                            pendingTitle = meta
                        }
                    }
                    line.startsWith("http://", true) || line.startsWith("https://", true) -> {
                        val ext = detectExtension(line) ?: "MP3"
                        val isVid = ext == "MP4"
                        items.add(
                            ParsedMediaLink(
                                originalUrl = line,
                                sourceKind = if (isVid) LinkSourceKind.DIRECT_VIDEO else LinkSourceKind.DIRECT_AUDIO,
                                title = pendingTitle?.ifBlank { null } ?: cleanFileName(line, "Track ${items.size + 1}"),
                                artist = pendingArtist?.ifBlank { null } ?: Uri.parse(line).host?.removePrefix("www.").orEmpty(),
                                album = cleanFileName(url, "M3U Playlist"),
                                thumbnailUrl = null,
                                isDirectDownloadable = true,
                                detectedFormat = ext,
                                complianceNote = "Extracted from M3U playlist.",
                            )
                        )
                        pendingTitle = null
                        pendingArtist = null
                    }
                }
            }

            if (items.isEmpty()) throw IllegalStateException("No downloadable HTTP(S) media links found inside that M3U playlist.")
            val trimmedItems = items.take(50)
            return ParsedMediaLink(
                originalUrl = url,
                sourceKind = LinkSourceKind.M3U_PLAYLIST,
                title = cleanFileName(url, "M3U Playlist"),
                artist = "${trimmedItems.size} songs found",
                album = "M3U Playlist",
                thumbnailUrl = null,
                isDirectDownloadable = true,
                detectedFormat = "M3U",
                complianceNote = "Extracted ${trimmedItems.size} direct audio/video tracks. Tap Download All to save them offline.",
                batchItems = trimmedItems,
            )
        }
    }

    private fun parseRssAudioFeed(url: String): ParsedMediaLink {
        val request = Request.Builder().url(url).header("User-Agent", "ResonaMusicPlayer/1.0").build()
        client.newCall(request).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Could not load RSS feed (HTTP ${res.code}).")
            val xml = res.body?.string().orEmpty()
            val feedTitle = Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</title>", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)?.trim().orEmpty().ifBlank { cleanFileName(url, "Audio Feed") }
            val itemRegex = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
            val encRegex = Regex("<enclosure[^>]*url=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
            val titleRegex = Regex("<title>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</title>", RegexOption.DOT_MATCHES_ALL)

            val parsedItems = mutableListOf<ParsedMediaLink>()
            itemRegex.findAll(xml).take(50).forEach { match ->
                val block = match.groupValues[1]
                val encUrl = encRegex.find(block)?.groupValues?.get(1)?.trim() ?: return@forEach
                val epTitle = titleRegex.find(block)?.groupValues?.get(1)?.trim().orEmpty()
                    .ifBlank { cleanFileName(encUrl, "Track ${parsedItems.size + 1}") }
                val ext = detectExtension(encUrl) ?: "MP3"
                parsedItems.add(
                    ParsedMediaLink(
                        originalUrl = encUrl,
                        sourceKind = if (ext == "MP4") LinkSourceKind.DIRECT_VIDEO else LinkSourceKind.DIRECT_AUDIO,
                        title = epTitle.replace(Regex("<[^>]+>"), "").trim(),
                        artist = feedTitle,
                        album = feedTitle,
                        thumbnailUrl = null,
                        isDirectDownloadable = true,
                        detectedFormat = ext,
                        complianceNote = "Extracted from public RSS audio feed.",
                    )
                )
            }
            if (parsedItems.isEmpty()) throw IllegalStateException("No audio enclosures found in that RSS feed.")
            return ParsedMediaLink(
                originalUrl = url,
                sourceKind = LinkSourceKind.RSS_FEED,
                title = feedTitle,
                artist = "${parsedItems.size} audio files found",
                album = feedTitle,
                thumbnailUrl = null,
                isDirectDownloadable = true,
                detectedFormat = "RSS",
                complianceNote = "Found ${parsedItems.size} direct audio items in this RSS feed. Tap Download All to save offline.",
                batchItems = parsedItems,
            )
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
                complianceNote = "Spotify DRM prevents downloading MP3 files directly from Spotify links. To batch-download all songs into Resona, paste an .m3u/.m3u8 playlist URL, an RSS audio feed, or multiple direct MP3/MP4 URLs (one per line).",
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
                complianceNote = "YouTube Terms block third-party stream ripping. Save this card or use an open .m3u playlist, RSS audio feed, or direct permissive MP3/MP4 links for batch offline downloads.",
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
        val cleanName = cleanFileName(url, "Direct Media Track")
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
                type.contains("mpegurl") || type.contains("m3u") -> parseM3uPlaylist(url)
                type.contains("rss") || type.contains("xml") -> parseRssAudioFeed(url)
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
                    "Unsupported URL. Paste a direct MP3/MP4, .m3u/.m3u8 playlist, RSS audio feed, multi-URL list, or Spotify/YouTube link."
                )
            }
        }
    }

    private fun detectExtension(url: String): String? {
        val path = Uri.parse(url).path?.lowercase().orEmpty()
        return listOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "mp4", "webm")
            .firstOrNull { path.endsWith(".$it") }?.uppercase()
    }

    private fun cleanFileName(url: String, fallback: String): String {
        val segment = Uri.parse(url).lastPathSegment?.substringBefore("?").orEmpty()
        return segment.substringBeforeLast(".")
            .replace(Regex("[_\\-]+"), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            .ifBlank { fallback }
    }
}
