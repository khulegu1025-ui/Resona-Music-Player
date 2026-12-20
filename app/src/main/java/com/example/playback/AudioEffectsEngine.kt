package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqHardwareState(
    val isHardwareAttached: Boolean = false,
    val bandCenterHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val enabled: Boolean = true,
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoost: Int = 0,
    val virtualizer: Int = 0,
)

class AudioEffectsEngine {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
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
            bb.enabled = current.enabled
            bassBoost = bb
        }

        runCatching {
            val virt = Virtualizer(0, audioSessionId)
            virt.enabled = current.enabled
            virtualizer = virt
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
        )
        applyToHardware()
    }

    @Synchronized
    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.value = _state.value.copy(bassBoost = clamped)
        runCatching {
            bassBoost?.takeIf { it.strengthSupported }?.setStrength(clamped.toShort())
        }
    }

    @Synchronized
    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _state.value = _state.value.copy(virtualizer = clamped)
        runCatching {
            virtualizer?.takeIf { it.strengthSupported }?.setStrength(clamped.toShort())
        }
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
    }

    @Synchronized
    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        attachedSessionId = 0
    }
}
