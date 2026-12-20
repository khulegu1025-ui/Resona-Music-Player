package com.example.playback

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.sqrt

data class LoudnessProfile(
    val rmsDbFs: Double,
    val peakDbFs: Double,
    val recommendedBoostMb: Int,
    val trailingSilenceMs: Long,
)

/**
 * Lightweight, permission-free PCM analyzer that uses MediaExtractor + MediaCodec
 * to measure true track loudness (for auto-volume normalization via LoudnessEnhancer)
 * and detect trailing dead silence (so smooth transitions can jump straight to the next song).
 */
object AudioLoudnessAnalyzer {

    private const val TARGET_RMS_DBFS = -14.0
    private const val MAX_BOOST_MB = 900 // +9.0 dB safe ceiling
    private const val HEADROOM_PEAK_DBFS = -1.0
    private const val SILENCE_THRESHOLD_AMP = 0.012 // ~ -38 dBFS
    private const val TAIL_SCAN_MS = 12_000L

    private val cache = ConcurrentHashMap<String, LoudnessProfile>()

    suspend fun analyze(context: Context, uriString: String): LoudnessProfile? = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext null
        // Skip remote HTTP streams to avoid extra network downloads during analysis
        if (uriString.startsWith("http://", true) || uriString.startsWith("https://", true)) {
            return@withContext null
        }
        cache[uriString]?.let { return@withContext it }

        val profile = runCatching {
            val uri = Uri.parse(uriString)
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                val audioTrackIndex = (0 until extractor.trackCount).firstOrNull { idx ->
                    extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return@runCatching null

                extractor.selectTrack(audioTrackIndex)
                val format = extractor.getTrackFormat(audioTrackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return@runCatching null
                val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    format.getLong(MediaFormat.KEY_DURATION)
                } else {
                    0L
                }
                if (durationUs < 2_000_000L) return@runCatching null

                val codec = MediaCodec.createDecoderByType(mime)
                try {
                    codec.configure(format, null, null, 0)
                    codec.start()

                    val rmsResult = measureDistributedLoudness(extractor, codec, durationUs)
                    val trailingSilenceMs = if (durationUs > 8_000_000L) {
                        measureTrailingSilenceMs(extractor, codec, durationUs)
                    } else 0L

                    val rmsDb = rmsResult.first
                    val peakDb = rmsResult.second

                    // Compute safe positive boost to raise quiet tracks toward -14 dBFS without clipping
                    val rawBoostDb = (TARGET_RMS_DBFS - rmsDb).coerceAtLeast(0.0)
                    val headroomCapDb = (HEADROOM_PEAK_DBFS - peakDb).coerceAtLeast(0.0)
                    val safeBoostDb = min(rawBoostDb, min(headroomCapDb + 1.5, MAX_BOOST_MB / 100.0))
                    val boostMb = (safeBoostDb * 100.0).toInt().coerceIn(0, MAX_BOOST_MB)

                    LoudnessProfile(
                        rmsDbFs = rmsDb,
                        peakDbFs = peakDb,
                        recommendedBoostMb = boostMb,
                        trailingSilenceMs = trailingSilenceMs,
                    )
                } finally {
                    runCatching { codec.stop() }
                    runCatching { codec.release() }
                }
            } finally {
                runCatching { extractor.release() }
            }
        }.getOrNull()

        if (profile != null) {
            cache[uriString] = profile
        }
        profile
    }

    private fun measureDistributedLoudness(
        extractor: MediaExtractor,
        codec: MediaCodec,
        durationUs: Long,
    ): Pair<Double, Double> {
        val sampleFractions = listOf(0.18, 0.35, 0.52, 0.68, 0.84)
        val bufferInfo = MediaCodec.BufferInfo()
        var sumSq = 0.0
        var totalSamples = 0L
        var maxPeak = 0.0001

        for (frac in sampleFractions) {
            val targetUs = (durationUs * frac).toLong()
            extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            codec.flush()

            var decodedForWindow = 0L
            var inputDone = false
            var iterations = 0
            val maxSamplesPerWindow = 22_000L // ~0.5s mono equivalent

            while (iterations < 45 && decodedForWindow < maxSamplesPerWindow) {
                iterations++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuf.hasRemaining()) {
                            val sample = shortBuf.get() / 32768.0
                            val a = abs(sample)
                            if (a > maxPeak) maxPeak = a
                            sumSq += sample * sample
                            totalSamples++
                            decodedForWindow++
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }

        if (totalSamples == 0L) return Pair(-14.0, -1.0)
        val rms = sqrt(sumSq / totalSamples).coerceAtLeast(0.0001)
        val rmsDb = 20.0 * log10(rms)
        val peakDb = 20.0 * log10(maxPeak)
        return Pair(rmsDb, peakDb)
    }

    private fun measureTrailingSilenceMs(
        extractor: MediaExtractor,
        codec: MediaCodec,
        durationUs: Long,
    ): Long {
        val startUs = (durationUs - TAIL_SCAN_MS * 1000L).coerceAtLeast(0L)
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        codec.flush()

        val bufferInfo = MediaCodec.BufferInfo()
        var lastAudibleUs = startUs
        var inputDone = false
        var iterations = 0

        while (iterations < 320) {
            iterations++
            if (!inputDone) {
                val inIdx = codec.dequeueInputBuffer(4_000)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        val size = extractor.readSampleData(inBuf, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
            }

            val outIdx = codec.dequeueOutputBuffer(bufferInfo, 4_000)
            if (outIdx >= 0) {
                val outBuf = codec.getOutputBuffer(outIdx)
                if (outBuf != null && bufferInfo.size > 0) {
                    outBuf.position(bufferInfo.offset)
                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                    val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    var chunkPeak = 0.0
                    while (shortBuf.hasRemaining()) {
                        val a = abs(shortBuf.get() / 32768.0)
                        if (a > chunkPeak) chunkPeak = a
                    }
                    if (chunkPeak > SILENCE_THRESHOLD_AMP) {
                        lastAudibleUs = bufferInfo.presentationTimeUs
                    }
                }
                val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                codec.releaseOutputBuffer(outIdx, false)
                if (isEos) break
            }
        }

        val tailUs = (durationUs - lastAudibleUs).coerceAtLeast(0L)
        val tailMs = tailUs / 1000L
        // Only trim meaningful silence (>= 1.2s), capped at 10s so we never clip a real soft fade-out
        return if (tailMs in 1_200L..10_000L) tailMs - 300L else 0L
    }
}
