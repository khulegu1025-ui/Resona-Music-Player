package com.example

import android.app.Application
import com.example.data.importmedia.LocalMediaImporter
import com.example.data.local.PreferencesRepository
import com.example.data.local.ResonaDatabase
import com.example.data.network.LyricsLookupService
import com.example.data.network.MediaDownloadManager
import com.example.data.network.OEmbedParserService
import com.example.data.network.OpenMusicDiscoveryService
import com.example.data.repository.EqualizerRepository
import com.example.data.repository.MusicRepository
import com.example.playback.AudioEffectsEngine
import com.example.playback.BluetoothAudioMonitor
import com.example.playback.PlaybackControllerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ResonaApplication : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: ResonaDatabase
        private set
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var musicRepository: MusicRepository
        private set
    lateinit var equalizerRepository: EqualizerRepository
        private set
    lateinit var audioEffectsEngine: AudioEffectsEngine
        private set
    lateinit var bluetoothAudioMonitor: BluetoothAudioMonitor
        private set
    lateinit var playbackController: PlaybackControllerManager
        private set
    lateinit var oEmbedParserService: OEmbedParserService
        private set
    lateinit var openMusicDiscoveryService: OpenMusicDiscoveryService
        private set
    lateinit var lyricsLookupService: LyricsLookupService
        private set
    lateinit var mediaDownloadManager: MediaDownloadManager
        private set
    lateinit var localMediaImporter: LocalMediaImporter
        private set
    lateinit var deviceAudioScanner: com.example.data.importmedia.DeviceAudioScanner
        private set

    override fun onCreate() {
        super.onCreate()
        database = ResonaDatabase.getInstance(this)
        preferencesRepository = PreferencesRepository(this)
        musicRepository = MusicRepository(
            trackDao = database.trackDao(),
            playlistDao = database.playlistDao(),
            downloadTaskDao = database.downloadTaskDao(),
        )
        equalizerRepository = EqualizerRepository(database.equalizerPresetDao())
        audioEffectsEngine = AudioEffectsEngine()
        bluetoothAudioMonitor = BluetoothAudioMonitor(this)
        bluetoothAudioMonitor.start()
        playbackController = PlaybackControllerManager(this)
        oEmbedParserService = OEmbedParserService()
        openMusicDiscoveryService = OpenMusicDiscoveryService()
        lyricsLookupService = LyricsLookupService()
        mediaDownloadManager = MediaDownloadManager(
            context = this,
            downloadTaskDao = database.downloadTaskDao(),
            trackDao = database.trackDao(),
            lyricsLookupService = lyricsLookupService,
        )
        localMediaImporter = LocalMediaImporter(this)
        deviceAudioScanner = com.example.data.importmedia.DeviceAudioScanner(this)

        playbackController.onTrackStartedCallback = { trackId ->
            applicationScope.launch {
                musicRepository.recordPlay(trackId)
            }
        }

        // Seed starter tracks/presets and hydrate persisted EQ parameters immediately
        applicationScope.launch {
            database.ensureSeeded(this@ResonaApplication)
            val prefs = preferencesRepository.userPreferences.first()
            audioEffectsEngine.setAllParams(
                enabled = prefs.eqEnabled,
                bandLevelsMb = prefs.bandLevelsMb,
                bassStrength = prefs.bassBoost,
                virtualizerStrength = prefs.virtualizer,
                preampGainMb = prefs.preampGainMb,
                reverbPreset = prefs.reverbPreset,
                balance = prefs.channelBalance,
            )
            playbackController.setShuffleAndRepeat(prefs.shuffleEnabled, prefs.repeatMode)
            playbackController.setPlaybackParameters(prefs.playbackSpeed, prefs.playbackPitch)
        }
    }

    override fun onTerminate() {
        bluetoothAudioMonitor.stop()
        audioEffectsEngine.releaseEffects()
        playbackController.release()
        super.onTerminate()
    }
}
