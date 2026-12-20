package com.example.playback

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.data.model.AudioOutputKind
import com.example.data.model.AudioOutputStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BluetoothAudioMonitor(
    context: Context,
    private val onExternalOutputConnected: (AudioOutputStatus) -> Unit = {},
    private val onExternalOutputDisconnected: (AudioOutputStatus) -> Unit = {},
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _outputStatus = MutableStateFlow(resolveCurrentOutput())
    val outputStatus: StateFlow<AudioOutputStatus> = _outputStatus.asStateFlow()

    private var registered = false

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            val prev = _outputStatus.value
            val next = resolveCurrentOutput()
            _outputStatus.value = next
            if (prev.kind == AudioOutputKind.SPEAKER && next.kind != AudioOutputKind.SPEAKER) {
                onExternalOutputConnected(next)
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            val prev = _outputStatus.value
            val next = resolveCurrentOutput()
            _outputStatus.value = next
            if (prev.kind != AudioOutputKind.SPEAKER && next.kind == AudioOutputKind.SPEAKER) {
                onExternalOutputDisconnected(prev)
            }
        }
    }

    fun start() {
        if (registered) return
        _outputStatus.value = resolveCurrentOutput()
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        registered = true
    }

    fun stop() {
        if (!registered) return
        runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
        registered = false
    }

    private fun resolveCurrentOutput(): AudioOutputStatus {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val btDevice = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                        device.type == AudioDeviceInfo.TYPE_BLE_BROADCAST))
        }
        if (btDevice != null) {
            val name = btDevice.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Headphones"
            return AudioOutputStatus(AudioOutputKind.BLUETOOTH, name)
        }

        val wiredDevice = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (wiredDevice != null) {
            return AudioOutputStatus(AudioOutputKind.WIRED, "Wired Headphones")
        }

        val usbDevice = outputs.firstOrNull { device ->
            device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                device.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (usbDevice != null) {
            val name = usbDevice.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Audio DAC"
            return AudioOutputStatus(AudioOutputKind.USB, name)
        }

        return AudioOutputStatus(AudioOutputKind.SPEAKER, "Device Speaker")
    }
}
