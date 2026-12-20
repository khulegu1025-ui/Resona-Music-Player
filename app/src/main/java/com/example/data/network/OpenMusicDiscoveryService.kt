package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OpenAudioAlbumResult(
    val identifier: String,
    val title: String,
    val artist: String,
    val year: String,
    val downloadsCount: Long,
    val licenseLabel: String,
    val coverUrl: String,
)

data class OpenAudioTrack(
    val trackNumber: Int,
    val title: String,
    val artist: String,
    val album: String,
    val format: String,
    val bitrateLabel: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val downloadUrl: String,
    val coverUrl: String,
) {
    fun toParsedMediaLink(): ParsedMediaLink = ParsedMediaLink(
        originalUrl = downloadUrl,
        sourceKind = LinkSourceKind.DIRECT_AUDIO,
        title = title,
        artist = artist,
        album = album,
        thumbnailUrl = coverUrl,
        isDirectDownloadable = true,
        detectedFormat = format,
        contentLengthBytes = sizeBytes,
        complianceNote = "Open-access audio from Internet Archive.",
    )
}

class OpenMusicDiscoveryService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val userAgent = "ResonaMusicPlayer/1.0 (https://github.com/resona-player)"

    /**
     * Searches public-domain & Creative Commons music collections on Internet Archive.
     * No API key or DRM circumvention required.
     */
    suspend fun searchOpenMusic(query: String, rows: Int = 18): Result<List<OpenAudioAlbumResult>> =
        withContext(Dispatchers.IO) {
            val cleaned = query.trim()
            if (cleaned.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter an artist, genre, or album name to search."))
            }

            runCatching {
                val lucene = "mediatype:audio AND (collection:jamendo OR collection:netlabels OR collection:opensource_audio OR collection:audio_music OR collection:78rpm) AND ($cleaned)"
                val url = buildString {
                    append("https://archive.org/advancedsearch.php")
                    append("?q=").append(URLEncoder.encode(lucene, "UTF-8"))
                    append("&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=downloads&fl[]=licenseurl")
                    append("&sort[]=downloads+desc")
                    append("&rows=").append(rows.coerceIn(1, 30))
                    append("&output=json")
                }

                val req = Request.Builder().url(url).header("User-Agent", userAgent).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        throw IllegalStateException("Open audio search returned HTTP ${res.code}.")
                    }
                    val root = JSONObject(res.body?.string().orEmpty())
                    val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
                    val results = mutableListOf<OpenAudioAlbumResult>()
                    for (i in 0 until docs.length()) {
                        val doc = docs.optJSONObject(i) ?: continue
                        val id = doc.optString("identifier").takeIf { it.isNotBlank() } ?: continue
                        val title = extractString(doc, "title").ifBlank { id }
                        val creator = extractString(doc, "creator").ifBlank { "Open Artist" }
                        val year = extractString(doc, "year")
                        val downloads = doc.optLong("downloads", 0L)
                        val licenseRaw = doc.optString("licenseurl").lowercase()
                        val licenseLabel = when {
                            licenseRaw.contains("publicdomain") || licenseRaw.contains("zero") -> "PUBLIC DOMAIN"
                            licenseRaw.contains("creativecommons") -> "CREATIVE COMMONS"
                            else -> "OPEN ARCHIVE"
                        }
                        results.add(
                            OpenAudioAlbumResult(
                                identifier = id,
                                title = title,
                                artist = creator,
                                year = year,
                                downloadsCount = downloads,
                                licenseLabel = licenseLabel,
                                coverUrl = "https://archive.org/services/img/$id",
                            )
                        )
                    }
                    results
                }
            }
        }

    /**
     * Loads the ordered audio tracklist for an Internet Archive item, picking the highest
     * available quality per track (FLAC when preferLossless=true, otherwise highest-quality MP3/OGG).
     */
    suspend fun fetchAlbumTracks(
        album: OpenAudioAlbumResult,
        preferLossless: Boolean,
    ): Result<List<OpenAudioTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://archive.org/metadata/${URLEncoder.encode(album.identifier, "UTF-8")}")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("Could not load tracklist (HTTP ${res.code}).")
                }
                val root = JSONObject(res.body?.string().orEmpty())
                val files = root.optJSONArray("files") ?: JSONArray()

                // Group by base filename (without extension) so we pick one best format per song
                data class RawFile(
                    val name: String,
                    val baseName: String,
                    val titleMeta: String,
                    val artistMeta: String,
                    val trackMeta: Int,
                    val formatExt: String,
                    val bitrateLabel: String,
                    val sizeBytes: Long,
                    val durationMs: Long,
                    val qualityRank: Int,
                )

                val candidatesByBase = linkedMapOf<String, MutableList<RawFile>>()
                for (i in 0 until files.length()) {
                    val f = files.optJSONObject(i) ?: continue
                    val name = f.optString("name").takeIf { it.isNotBlank() } ?: continue
                    if (f.optString("private").equals("true", ignoreCase = true)) continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in setOf("flac", "mp3", "m4a", "ogg", "wav")) continue

                    // Skip low-bitrate 64kb preview derivatives if standard files exist
                    val lowerFormat = f.optString("format").lowercase()
                    val rank = when (ext) {
                        "flac" -> if (preferLossless) 100 else 65
                        "wav" -> if (preferLossless) 95 else 55
                        "m4a" -> 80
                        "mp3" -> when {
                            lowerFormat.contains("vbr") -> 88
                            lowerFormat.contains("320") || name.contains("320") -> 92
                            lowerFormat.contains("128") -> 70
                            lowerFormat.contains("64") -> 30
                            else -> 82
                        }
                        "ogg" -> 60
                        else -> 10
                    }

                    val baseName = name.substringBeforeLast('.')
                        .replace(Regex("_vbr$", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("_64kb$", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("_128kb$", RegexOption.IGNORE_CASE), "")
                        .lowercase()

                    val sizeBytes = f.optString("size").toLongOrNull() ?: 0L
                    val lengthRaw = f.optString("length")
                    val durationMs = parseLengthMs(lengthRaw)
                    val trackNum = f.optString("track").substringBefore("/").toIntOrNull() ?: 0
                    val titleMeta = f.optString("title").ifBlank { cleanTrackName(name) }
                    val artistMeta = f.optString("artist").ifBlank { album.artist }
                    val bitrateLabel = when (ext) {
                        "flac" -> "LOSSLESS"
                        "wav" -> "PCM WAV"
                        else -> f.optString("bitrate").takeIf { it.isNotBlank() }?.let { "${it} kbps" } ?: ext.uppercase()
                    }

                    candidatesByBase.getOrPut(baseName) { mutableListOf() }.add(
                        RawFile(
                            name = name,
                            baseName = baseName,
                            titleMeta = titleMeta,
                            artistMeta = artistMeta,
                            trackMeta = trackNum,
                            formatExt = ext.uppercase(),
                            bitrateLabel = bitrateLabel,
                            sizeBytes = sizeBytes,
                            durationMs = durationMs,
                            qualityRank = rank,
                        )
                    )
                }

                val selected = candidatesByBase.values
                    .mapNotNull { group -> group.maxByOrNull { it.qualityRank } }
                    .sortedWith(
                        compareBy<RawFile> { if (it.trackMeta > 0) it.trackMeta else Int.MAX_VALUE }
                            .thenBy { it.name.lowercase() }
                    )
                    .take(50)

                if (selected.isEmpty()) {
                    throw IllegalStateException("No downloadable MP3/FLAC/OGG audio files found in this item.")
                }

                selected.mapIndexed { idx, file ->
                    val encodedName = file.name.split("/")
                        .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                    OpenAudioTrack(
                        trackNumber = if (file.trackMeta > 0) file.trackMeta else idx + 1,
                        title = file.titleMeta,
                        artist = file.artistMeta,
                        album = album.title,
                        format = file.formatExt,
                        bitrateLabel = file.bitrateLabel,
                        sizeBytes = file.sizeBytes,
                        durationMs = file.durationMs,
                        downloadUrl = "https://archive.org/download/${album.identifier}/$encodedName",
                        coverUrl = album.coverUrl,
                    )
                }
            }
        }
    }

    private fun extractString(obj: JSONObject, key: String): String {
        val raw = obj.opt(key) ?: return ""
        return when (raw) {
            is JSONArray -> raw.optString(0)
            else -> raw.toString()
        }.trim()
    }

    private fun parseLengthMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        raw.toDoubleOrNull()?.let { return (it * 1000.0).toLong() }
        val parts = raw.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000L
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun cleanTrackName(fileName: String): String {
        return fileName
            .substringAfterLast("/")
            .substringBeforeLast(".")
            .replace(Regex("[_]+"), " ")
            .replace(Regex("^\\d{1,3}[\\s\\-._]+"), "")
            .trim()
            .ifBlank { fileName.substringBeforeLast(".") }
    }
}
