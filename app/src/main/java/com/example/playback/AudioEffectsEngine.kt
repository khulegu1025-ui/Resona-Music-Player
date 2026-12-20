package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReverbPresetOption(val code: Short, val label: String) {
    NONE(PresetReverb.PRESET_NONE, "Off"),
    SMALL_ROOM(PresetReverb.PRESET_SMALLROOM, "Small Room"),
    MEDIUM_ROOM(PresetReverb.PRESET_MEDIUMROOM, "Studio"),
    LARGE_ROOM(PresetReverb.PRESET_LARGEROOM, "Warm Room"),
    MEDIUM_HALL(PresetReverb.PRESET_MEDIUMHALL, "Hall"),
    LARGE_HALL(PresetReverb.PRESET_LARGEHALL, "Concert"),
    PLATE(PresetReverb.PRESET_PLATE, "Plate"),
}

data class EqHardwareState(
    val isHardwareAttached: Boolean = false,
    val bandCenterHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val enabled: Boolean = true,
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
    val preampGainMb: Int = 0, // 0 to +1200 mB (LoudnessEnhancer manual)
    val normalizationGainMb: Int = 0, // 0 to +900 mB (auto loudness normalization)
    val reverbPreset: ReverbPresetOption = ReverbPresetOption.NONE,
    val balance: Float = 0f, // -1.0 (Left) to +1.0 (Right)
    val loudnessAttached: Boolean = false,
    val reverbAttached: Boolean = false,
)

class AudioEffectsEngine {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var presetReverb: PresetReverb? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(EqHardwareState())
    val state: StateFlow<EqHardwareState> = _state.asStateFlow()

    @Synchronized
    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        val current = _state.value
        var attached = false
        var loudnessOk = false
        var reverbOk = false
        var freqs = current.bandCenterHz
        var minMb = current.minLevelMb
        var maxMb = current.maxLevelMb

        runCatching {
            val eq = Equalizer(0, audioSessionId)
            val bands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            if (range != null && range.size >= 2) {
                minMb = range[0].toInt()
                maxMb = range[1].toInt()
            }
            freqs = (0 until bands).map { band ->
                (eq.getCenterFreq(band.toShort()) / 1000).coerceAtLeast(30)
            }
            eq.enabled = current.enabled
            equalizer = eq
            attached = true
        }

        runCatching {
            val bb = BassBoost(0, audioSessionId)
            bb.enabled = current.enabled && current.bassBoost > 0
            bassBoost = bb
        }

        runCatching {
            val virt = Virtualizer(0, audioSessionId)
            virt.enabled = current.enabled && current.virtualizer > 0
            virtualizer = virt
        }

        runCatching {
            val le = LoudnessEnhancer(audioSessionId)
            val totalGain = effectiveLoudnessGainMb(current.enabled, current.preampGainMb, current.normalizationGainMb)
            le.enabled = totalGain > 0
            le.setTargetGain(totalGain)
            loudnessEnhancer = le
            loudnessOk = true
        }

        runCatching {
            val rev = PresetReverb(0, audioSessionId)
            rev.preset = current.reverbPreset.code
            rev.enabled = current.enabled && current.reverbPreset != ReverbPresetOption.NONE
            presetReverb = rev
            reverbOk = true
        }

        val normalizedBands = if (current.bandLevelsMb.size == freqs.size) {
            current.bandLevelsMb
        } else {
            List(freqs.size) { i ->
                current.bandLevelsMb.getOrElse(i) { 0 }.coerceIn(minMb, maxMb)
            }
        }

        _state.value = current.copy(
            isHardwareAttached = attached,
            loudnessAttached = loudnessOk,
            reverbAttached = reverbOk,
            bandCenterHz = freqs,
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            bandLevelsMb = normalizedBands,
        )
        applyToHardware()
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(enabled = enabled)
        applyToHardware()
    }

    @Synchronized
    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val current = _state.value
        if (bandIndex !in current.bandLevelsMb.indices) return
        val clamped = levelMb.coerceIn(current.minLevelMb, current.maxLevelMb)
        val updated = current.bandLevelsMb.toMutableList().apply { this[bandIndex] = clamped }
        _state.value = current.copy(bandLevelsMb = updated)
        runCatching {
            equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
        }
    }

    @Synchronized
    fun setAllParams(
        enabled: Boolean,
        bandLevelsMb: List<Int>,
        bassStrength: Int,
        virtualizerStrength: Int,
        preampGainMb: Int = _state.value.preampGainMb,
        reverbPreset: ReverbPresetOption = _state.value.reverbPreset,
        balance: Float = _state.value.balance,
    ) {
        val current = _state.value
        val count = current.bandCenterHz.size
        val mapped = List(count) { i ->
            bandLevelsMb.getOrElse(i) { 0 }.coerceIn(current.minLevelMb, current.maxLevelMb)
        }
        _state.value = current.copy(
            enabled = enabled,
            bandLevelsMb = mapped,
            bassBoost = bassStrength.coerceIn(0, 1000),
            virtualizer = virtualizerStrength.coerceIn(0, 1000),
            preampGainMb = preampGainMb.coerceIn(0, 1200),
            reverbPreset = reverbPreset,
            balance = balance.coerceIn(-1f, 1f),
        )
        applyToHardware()
    }

    @Synchronized
    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.value = _state.value.copy(bassBoost = clamped)
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = _state.value.enabled && clamped > 0
                if (bb.strengthSupported) bb.setStrength(clamped.toShort())
            }
        }
    }

    @Synchronized
    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.value = _state.value.copy(virtualizer = clamped)
        runCatching {
            virtualizer?.let { virt ->
                virt.enabled = _state.value.enabled && clamped > 0
                if (virt.strengthSupported) virt.setStrength(clamped.toShort())
            }
        }
    }

    @Synchronized
    fun setPreampGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 1200)
        val next = _state.value.copy(preampGainMb = clamped)
        _state.value = next
        applyLoudness(next)
    }

    @Synchronized
    fun setNormalizationGain(gainMb: Int) {
        val clamped = gainMb.coerceIn(0, 900)
        val next = _state.value.copy(normalizationGainMb = clamped)
        _state.value = next
        applyLoudness(next)
    }

    private fun effectiveLoudnessGainMb(eqEnabled: Boolean, preampMb: Int, normMb: Int): Int {
        val activePreamp = if (eqEnabled) preampMb else 0
        return (activePreamp + normMb).coerceIn(0, 1200)
    }

    private fun applyLoudness(s: EqHardwareState) {
        runCatching {
            loudnessEnhancer?.let { le ->
                val totalGain = effectiveLoudnessGainMb(s.enabled, s.preampGainMb, s.normalizationGainMb)
                le.enabled = totalGain > 0
                le.setTargetGain(totalGain)
            }
        }
    }

    @Synchronized
    fun setReverbPreset(preset: ReverbPresetOption) {
        _state.value = _state.value.copy(reverbPreset = preset)
        runCatching {
            presetReverb?.let { rev ->
                rev.preset = preset.code
                rev.enabled = _state.value.enabled && preset != ReverbPresetOption.NONE
            }
        }
    }

    @Synchronized
    fun setBalance(balance: Float) {
        _state.value = _state.value.copy(balance = balance.coerceIn(-1f, 1f))
    }

    private fun applyToHardware() {
        val s = _state.value
        runCatching {
            equalizer?.let { eq ->
                eq.enabled = s.enabled
                s.bandLevelsMb.forEachIndexed { idx, level ->
                    if (idx < eq.numberOfBands) {
                        eq.setBandLevel(idx.toShort(), level.coerceIn(s.minLevelMb, s.maxLevelMb).toShort())
                    }
                }
            }
        }
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = s.enabled && s.bassBoost > 0
                if (bb.strengthSupported) bb.setStrength(s.bassBoost.toShort())
            }
        }
        runCatching {
            virtualizer?.let { virt ->
                virt.enabled = s.enabled && s.virtualizer > 0
                if (virt.strengthSupported) virt.setStrength(s.virtualizer.toShort())
            }
        }
        applyLoudness(s)
        runCatching {
            presetReverb?.let { rev ->
                rev.preset = s.reverbPreset.code
                rev.enabled = s.enabled && s.reverbPreset != ReverbPresetOption.NONE
            }
        }
    }

    @Synchronized
    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        runCatching { presetReverb?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        presetReverb = null
        attachedSessionId = 0
    }
}
