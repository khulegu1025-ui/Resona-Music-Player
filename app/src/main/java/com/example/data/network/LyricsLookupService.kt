package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class LyricsLookupResult(
    val id: Long = 0L,
    val title: String,
    val artist: String,
    val albumName: String = "",
    val durationSec: Int = 0,
    val syncedLyrics: String?,
    val plainLyrics: String?,
    val isInstrumental: Boolean,
) {
    val bestText: String?
        get() = syncedLyrics?.takeIf { it.isNotBlank() } ?: plainLyrics?.takeIf { it.isNotBlank() }
    val isSynced: Boolean
        get() = !syncedLyrics.isNullOrBlank()
}

class LyricsLookupService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val userAgent = "ResonaMusicPlayer/1.0 (https://github.com/resona-player)"

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
    ): Result<LyricsLookupResult> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = cleanQuery(artist)
        if (cleanTitle.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Track title is required to fetch lyrics."))
        }

        // 1. Try exact /api/get when artist and duration are available
        if (cleanArtist.isNotBlank() && durationMs >= 5_000L && !isGenericArtist(cleanArtist)) {
            val exact = runCatching {
                val durSec = (durationMs / 1000L).toInt()
                val params = buildString {
                    append("artist_name=").append(enc(cleanArtist))
                    append("&track_name=").append(enc(cleanTitle))
                    if (album.isNotBlank() && !isGenericAlbum(album)) {
                        append("&album_name=").append(enc(cleanQuery(album)))
                    }
                    append("&duration=").append(durSec)
                }
                val req = Request.Builder()
                    .url("https://lrclib.net/api/get?$params")
                    .header("User-Agent", userAgent)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) null
                    else parseSingle(JSONObject(res.body?.string().orEmpty()))
                }
            }.getOrNull()

            if (exact != null && (exact.bestText != null || exact.isInstrumental)) {
                return@withContext Result.success(exact)
            }
        }

        // 2. Fallback to /api/search with track + artist
        val searchResult = runCatching {
            val query = buildString {
                if (cleanArtist.isNotBlank() && !isGenericArtist(cleanArtist)) {
                    append("track_name=").append(enc(cleanTitle))
                    append("&artist_name=").append(enc(cleanArtist))
                } else {
                    append("q=").append(enc(cleanTitle))
                }
            }
            val req = Request.Builder()
                .url("https://lrclib.net/api/search?$query")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("Lyrics service returned HTTP ${res.code}.")
                }
                val arr = JSONArray(res.body?.string().orEmpty())
                pickBestMatch(arr, durationMs)
            }
        }

        // 3. Broad fallback using free-text title only if structured search returned nothing
        val candidate = searchResult.getOrNull() ?: runCatching {
            val req = Request.Builder()
                .url("https://lrclib.net/api/search?q=${enc(cleanTitle)}")
                .header("User-Agent", userAgent)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) null
                else pickBestMatch(JSONArray(res.body?.string().orEmpty()), durationMs)
            }
        }.getOrNull()

        if (candidate != null && candidate.bestText != null) {
            Result.success(candidate)
        } else if (candidate?.isInstrumental == true) {
            Result.success(candidate)
        } else {
            Result.failure(NoSuchElementException("No lyrics found on LRCLIB for \"$cleanTitle\"."))
        }
    }

    suspend fun searchLyricsList(query: String): Result<List<LyricsLookupResult>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a song title, artist, or phrase to search lyrics."))
            }
            runCatching {
                val req = Request.Builder()
                    .url("https://lrclib.net/api/search?q=${enc(trimmed)}")
                    .header("User-Agent", userAgent)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        throw IllegalStateException("Lyrics search returned HTTP ${res.code}.")
                    }
                    val arr = JSONArray(res.body?.string().orEmpty())
                    val list = mutableListOf<LyricsLookupResult>()
                    for (i in 0 until arr.length().coerceAtMost(20)) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val parsed = parseSingle(obj)
                        if (parsed.bestText != null || parsed.isInstrumental) {
                            list.add(parsed)
                        }
                    }
                    list.sortedByDescending { it.isSynced }
                }
            }
        }

    private fun pickBestMatch(array: JSONArray, targetDurationMs: Long): LyricsLookupResult? {
        if (array.length() == 0) return null
        val targetSec = targetDurationMs / 1000.0
        var best: LyricsLookupResult? = null
        var bestScore = Double.MIN_VALUE

        for (i in 0 until array.length().coerceAtMost(15)) {
            val obj = array.optJSONObject(i) ?: continue
            val parsed = parseSingle(obj)
            val dur = obj.optDouble("duration", 0.0)
            var score = 0.0
            if (parsed.isSynced) score += 100.0
            else if (!parsed.plainLyrics.isNullOrBlank()) score += 40.0
            else if (parsed.isInstrumental) score += 10.0

            if (targetSec > 5.0 && dur > 5.0) {
                val diff = abs(dur - targetSec)
                score -= diff.coerceAtMost(60.0)
            }

            if (score > bestScore) {
                bestScore = score
                best = parsed
            }
        }
        return best
    }

    private fun parseSingle(obj: JSONObject): LyricsLookupResult {
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return LyricsLookupResult(
            id = obj.optLong("id", 0L),
            title = obj.optString("trackName"),
            artist = obj.optString("artistName"),
            albumName = obj.optString("albumName").takeIf { it != "null" }.orEmpty(),
            durationSec = obj.optDouble("duration", 0.0).toInt(),
            syncedLyrics = synced,
            plainLyrics = plain,
            isInstrumental = obj.optBoolean("instrumental", false),
        )
    }

    private fun cleanQuery(raw: String): String {
        return raw
            .replace(Regex("\\([^)]*(official|audio|video|lyrics|remaster|hd|hq|mv)[^)]*\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\[[^]]*(official|audio|video|lyrics|remaster|hd|hq|mv)[^]]*\\]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^\\d{1,3}[.\\-_\\s]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isGenericArtist(artist: String): Boolean {
        val lower = artist.lowercase()
        return lower in setOf("unknown", "unknown artist", "various artists", "local import", "direct source", "archive.org")
    }

    private fun isGenericAlbum(album: String): Boolean {
        val lower = album.lowercase()
        return lower in setOf("unknown", "unknown album", "batch import", "direct downloads", "offline videos")
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
