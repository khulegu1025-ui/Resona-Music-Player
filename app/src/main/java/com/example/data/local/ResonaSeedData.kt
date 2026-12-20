package com.example.data.local

import android.content.Context
import com.example.R
import com.example.data.model.EqualizerPresetEntity
import com.example.data.model.PlaylistEntity
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSourceType

object ResonaSeedData {

    fun rawUri(context: Context, rawResId: Int): String =
        "android.resource://${context.packageName}/$rawResId"

    fun starterTracks(context: Context): List<TrackEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            TrackEntity(
                title = "Amber Echoes",
                artist = "Resona Studio",
                album = "Obsidian Sessions",
                durationMs = 32_000L,
                audioUri = rawUri(context, R.raw.track_amber_echoes),
                videoUri = rawUri(context, R.raw.video_amber_echoes),
                coverKey = "amber",
                sourceType = TrackSourceType.BUNDLED.name,
                formatBadge = "MP3 + MP4",
                bitrateKbps = 320,
                moodTag = "Late Night",
                isFavorite = true,
                playCount = 12,
                lastPlayedAt = now - 300_000L,
                addedAt = now - 10_000L,
                lyricsLrc = """
                    [00:00.50]Warm needle settles on the obsidian groove
                    [00:04.20]Amber light sweeps slowly through the studio room
                    [00:08.10]Sub-bass humming low beneath the evening dust
                    [00:12.00]Every chord remembers how to breathe and trust
                    [00:16.10]Echoes fade to gold between the left and right
                    [00:20.20]Stay inside the quiet pulse of midnight light
                    [00:24.30]Nothing left to chase when every note aligns
                    [00:28.20]Hold the warmth a moment as the tape unwinds
                """.trimIndent(),
            ),
            TrackEntity(
                title = "Midnight Frequency",
                artist = "Kairo Vance",
                album = "Nocturne Telemetry",
                durationMs = 32_000L,
                audioUri = rawUri(context, R.raw.track_midnight_frequency),
                coverKey = "midnight",
                sourceType = TrackSourceType.BUNDLED.name,
                formatBadge = "MP3",
                bitrateKbps = 320,
                moodTag = "Studio Focus",
                isFavorite = false,
                playCount = 7,
                lastPlayedAt = now - 1_800_000L,
                addedAt = now - 20_000L,
                lyricsLrc = """
                    [00:00.60]Streetlights bend like amber glass across the bridge
                    [00:05.00]Mist collects along the quiet iron ridge
                    [00:09.40]Static clears and opens up a deeper lane
                    [00:13.80]Low frequencies dissolve the rhythm of the rain
                    [00:18.20]Footsteps keep the tempo as the harbor sleeps
                    [00:22.60]Signal glowing softly where the shadow creeps
                    [00:27.00]Tune the dial until the silence starts to sing
                """.trimIndent(),
            ),
            TrackEntity(
                title = "Warm Analog",
                artist = "Elena Moreau",
                album = "Vacuum Tube Studies",
                durationMs = 32_000L,
                audioUri = rawUri(context, R.raw.track_warm_analog),
                coverKey = "analog",
                sourceType = TrackSourceType.BUNDLED.name,
                formatBadge = "MP3",
                bitrateKbps = 256,
                moodTag = "Bass Lab",
                isFavorite = true,
                playCount = 9,
                lastPlayedAt = now - 3_600_000L,
                addedAt = now - 30_000L,
                lyricsLrc = """
                    [00:00.40]Filaments ignite behind the darkened glass
                    [00:04.50]Brass dials catch the glow as gentle rhythms pass
                    [00:08.70]Harmonics bloom in layers rich and round and wide
                    [00:12.90]Let the gentle warmth of vintage coils preside
                    [00:17.20]Turn the mid-range up and hear the timber breathe
                    [00:21.50]Soft electric keys across a velvet weave
                    [00:25.90]Analog precision, built to last the night
                """.trimIndent(),
            ),
            TrackEntity(
                title = "Quiet Horizon",
                artist = "Sora Takahashi",
                album = "Still Water Tapes",
                durationMs = 32_000L,
                audioUri = rawUri(context, R.raw.track_quiet_horizon),
                coverKey = "horizon",
                sourceType = TrackSourceType.BUNDLED.name,
                formatBadge = "MP3",
                bitrateKbps = 320,
                moodTag = "Acoustic",
                isFavorite = false,
                playCount = 4,
                lastPlayedAt = now - 7_200_000L,
                addedAt = now - 40_000L,
                lyricsLrc = """
                    [00:00.50]A thin horizon burning amber on the sea
                    [00:05.20]Obsidian ripples moving calm and endlessly
                    [00:09.90]Let the open fifths drift out beyond the shore
                    [00:14.60]Nothing pulling backwards from the open door
                    [00:19.40]Every whispered chord reflects the fading flame
                    [00:24.10]Different evening sky, the quiet feels the same
                    [00:28.50]Close your eyes and let the golden line remain
                """.trimIndent(),
            ),
        )
    }

    fun starterPlaylists(): List<PlaylistEntity> = listOf(
        PlaylistEntity(
            name = "Late Night Reference",
            description = "Warm low-end sessions tuned for closed-back headphones",
            coverKey = "amber",
        ),
        PlaylistEntity(
            name = "Focus & Signal",
            description = "Distraction-free instrumentals for deep evening work",
            coverKey = "midnight",
        ),
    )

    // Band levels in millibels (range typically -1500 to +1500 mB across 5 bands: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz)
    fun builtInPresets(): List<EqualizerPresetEntity> = listOf(
        EqualizerPresetEntity(
            name = "Flat",
            description = "Pure uncolored studio reference",
            bandLevelsCsv = "0,0,0,0,0",
            bassBoost = 0,
            virtualizer = 0,
            isBuiltIn = true,
        ),
        EqualizerPresetEntity(
            name = "Bass Boost",
            description = "Deep punchy sub-bass with controlled mids",
            bandLevelsCsv = "950,550,0,-100,150",
            bassBoost = 720,
            virtualizer = 180,
            isBuiltIn = true,
        ),
        EqualizerPresetEntity(
            name = "Cinematic",
            description = "Wide soundstage with dramatic lows and airy highs",
            bandLevelsCsv = "700,250,-200,350,650",
            bassBoost = 520,
            virtualizer = 780,
            isBuiltIn = true,
        ),
        EqualizerPresetEntity(
            name = "Moody",
            description = "Warm velvet tilt for late-night lo-fi and ambient",
            bandLevelsCsv = "500,350,-150,-450,-650",
            bassBoost = 380,
            virtualizer = 320,
            isBuiltIn = true,
        ),
        EqualizerPresetEntity(
            name = "Vocal Clarity",
            description = "Forward midrange presence and crisp articulation",
            bandLevelsCsv = "-250,-100,550,700,350",
            bassBoost = 80,
            virtualizer = 220,
            isBuiltIn = true,
        ),
        EqualizerPresetEntity(
            name = "Acoustic",
            description = "Balanced sparkle for strings, keys, and live rooms",
            bandLevelsCsv = "250,150,200,450,550",
            bassBoost = 150,
            virtualizer = 420,
            isBuiltIn = true,
        ),
    )
}
