# Resona — Offline-First Android Music Player

Resona is a modern, distraction-free, free offline-first Android music player designed for high-quality local playback, seamless media management, hardware equalizer tuning, and rich dark studio aesthetics.

## Features

- **Offline-First Playback & Starter Library**
  - Ships with 4 pre-bundled playable stereo studio tracks, bespoke album artwork, timed `.lrc` synced lyrics, and a companion audio-reactive MP4 music video so playback works immediately on launch.
  - Zero-permission **Storage Access Framework (SAF)** import for local MP3, FLAC, WAV, M4A, OGG, and MP4 files with automatic ID3 tag and embedded album art extraction.
  - Per-track metadata editor, custom cover art attachment (Android Photo Picker), companion MP4 video linking, and `.lrc` lyrics file import.
- **Compliant Link Parsing & Direct Downloader**
  - Paste **Spotify** or **YouTube / YouTube Music** URLs to fetch public metadata (title, artist, thumbnail) via oEmbed APIs — no API key required.
  - Direct copyright-permissive HTTP(S) `.mp3`, `.m4a`, `.wav`, `.ogg`, `.flac`, or `.mp4` links stream directly into app-private offline storage with live progress, cancellation, and retry.
  - Strictly honors platform Terms of Service and copyright compliance (no DRM circumvention or stream scraping).
- **Media3 Playback Engine & Hardware Equalizer**
  - Background playback via `MediaSessionService` (`ExoPlayer` 1.11.1) with audio focus management, lock-screen controls, and low-latency buffering.
  - Live **Bluetooth & Audio Output monitoring** (`AudioDeviceCallback` + `ACTION_AUDIO_BECOMING_NOISY`) with automatic pause on disconnect and optional auto-resume on reconnect.
  - Built-in multi-band **Equalizer**, **Bass Boost**, and **Stereo Virtualizer** bound to ExoPlayer's audio session ID, featuring a live Canvas frequency-response curve and curated presets (*Flat*, *Bass Boost*, *Cinematic*, *Moody*, *Vocal Clarity*, *Acoustic*, plus custom saved presets).
- **Obsidian & Amber Studio UI**
  - Deep obsidian dark theme with warm amber accents (`Sora`, `Plus Jakarta Sans`, and `JetBrains Mono` bundled locally), plus an optional **Warm Ivory** light theme and **Follow System** mode.
  - Adaptive navigation (`NavigationBar` on phones, `NavigationRail` on tablets/foldables), persistent floating Mini-Player, dynamic full-screen **Now Playing** screen with auto-scrolling tap-to-seek **Synced Lyrics**, **Audio / Video** toggle (`PlayerView`), and **Up Next** queue sheet.
- **Responsive Home Screen Widget**
  - Built with **Jetpack Glance (`1.2.0`)** displaying the current track, album art, playback status, and `Previous` / `Play-Pause` / `Next` controls with one-tap deep linking to Now Playing.

## Tech Stack

| Layer | Technology |
| --- | --- |
| Language & UI | Kotlin, Jetpack Compose, Material 3 |
| Audio & Video | AndroidX Media3 (`ExoPlayer`, `MediaSessionService`, `PlayerView`) |
| DSP Audio | `android.media.audiofx` (`Equalizer`, `BassBoost`, `Virtualizer`) |
| Local Persistence | Room Database (KSP) + Jetpack DataStore Preferences |
| Networking | OkHttp + Retrofit (public oEmbed & direct media downloads) |
| Image Loading | Coil Compose |
| Home Widget | Jetpack Glance AppWidget |
| Fonts | Local bundled `Sora`, `Plus Jakarta Sans`, `JetBrains Mono` |

## Architecture Overview

Resona follows **MVVM + Repository** architecture:

```text
Compose UI (Home, Library, Search, Equalizer, Settings, Now Playing)
        │  StateFlow / Actions
ResonaMainViewModel
        ├── MusicRepository / EqualizerRepository ──► Room DB + DataStore
        ├── PlaybackControllerManager ──► ResonaPlaybackService (Media3 + AudioFX + BT Monitor)
        ├── OEmbedParserService / MediaDownloadManager ──► OkHttp ──► Offline Private Storage
        ├── LocalMediaImporter ──► SAF + MediaMetadataRetriever + Photo Picker
        └── ResonaGlanceWidget ◄── WidgetSnapshot (DataStore)
```

## Build & Run

1. Open the project in **Android Studio** (or build via Gradle CLI).
2. Let Gradle sync dependencies.
3. Run on a device or emulator running **Android 7.0 (API 24) or higher**.
   ```bash
   ./gradlew :app:assembleDebug
   ```
4. To add the widget: long-press your Android home screen → **Widgets** → **Resona**.

## Permissions & Privacy

- `INTERNET` / `ACCESS_NETWORK_STATE`: Used only for public oEmbed metadata lookups and user-initiated direct media downloads.
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` / `WAKE_LOCK`: Required for uninterrupted background audio playback.
- `POST_NOTIFICATIONS`: Requested at runtime on Android 13+ for playback controls.
- **No broad storage permissions** (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*`). All imports use Android's zero-permission SAF & Photo Picker.

## Pushing to GitHub

See [PUSH_TO_GITHUB.md](./PUSH_TO_GITHUB.md) in this folder for step-by-step instructions.
