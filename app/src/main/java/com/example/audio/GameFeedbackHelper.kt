package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import com.example.model.AudioOutputDevice

class GameFeedbackHelper(private val context: Context) {
    private var toneGenerator: ToneGenerator? = null
    private var focusRequest: AudioFocusRequest? = null
    private var communicationModeActive = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        Log.d(TAG, "Audio focus changed: $change")
    }

    private fun getOrCreateTone(): ToneGenerator? {
        return try {
            toneGenerator ?: ToneGenerator(AudioManager.STREAM_MUSIC, 45).also { toneGenerator = it }
        } catch (_: Exception) {
            null
        }
    }

    fun playFlipClick(enabled: Boolean) {
        if (!enabled) return
        try {
            getOrCreateTone()?.startTone(ToneGenerator.TONE_PROP_BEEP, 35)
        } catch (_: Exception) {
        }
    }

    fun playConfirmChime(enabled: Boolean) {
        if (!enabled) return
        try {
            getOrCreateTone()?.startTone(ToneGenerator.TONE_PROP_ACK, 80)
        } catch (_: Exception) {
        }
    }

    fun playWinChime(enabled: Boolean) {
        if (!enabled) return
        try {
            getOrCreateTone()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
        } catch (_: Exception) {
        }
    }

    fun enterCommunicationMode(device: AudioOutputDevice): Boolean {
        return try {
            val am = context.getSystemService(AudioManager::class.java) ?: return false
            val focusResult = requestCommunicationFocus(am)
            if (am.mode != AudioManager.MODE_IN_COMMUNICATION) {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
            }
            communicationModeActive = true
            val routed = applyAudioOutputInternal(am, device)
            val unlocked = (focusResult != AudioManager.AUDIOFOCUS_REQUEST_FAILED) && routed
            Log.d(
                TAG,
                "enterCommunicationMode device=$device mode=${am.mode} focus=$focusResult routed=$routed unlocked=$unlocked",
            )
            unlocked
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enter communication audio mode: ${e.message}")
            false
        }
    }

    fun applyAudioOutput(device: AudioOutputDevice): Boolean {
        return try {
            val am = context.getSystemService(AudioManager::class.java) ?: return false
            if (communicationModeActive && am.mode != AudioManager.MODE_IN_COMMUNICATION) {
                am.mode = AudioManager.MODE_IN_COMMUNICATION
            }
            applyAudioOutputInternal(am, device)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to route audio output: ${e.message}")
            false
        }
    }

    private fun applyAudioOutputInternal(am: AudioManager, device: AudioOutputDevice): Boolean {
        var deviceApplied = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val available = am.availableCommunicationDevices
            val target = when (device) {
                AudioOutputDevice.SPEAKER -> {
                    available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                }
                AudioOutputDevice.EARPIECE -> {
                    available.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    } ?: available.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
            }
            if (target != null) {
                if (am.communicationDevice?.id == target.id) {
                    deviceApplied = true
                } else {
                    deviceApplied = am.setCommunicationDevice(target)
                    Log.d(
                        TAG,
                        "setCommunicationDevice(${target.type}/${target.productName}) -> $deviceApplied",
                    )
                }
            } else {
                Log.d(TAG, "No matching communication device found for $device in $available")
            }
        }
        val wantSpeaker = (device == AudioOutputDevice.SPEAKER)
        @Suppress("DEPRECATION")
        if (am.isSpeakerphoneOn != wantSpeaker) {
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = wantSpeaker
        }
        return deviceApplied
    }

    private fun requestCommunicationFocus(am: AudioManager): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = focusRequest
            val req = existing ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN,
            )
        }
    }

    fun exitCommunicationMode() {
        try {
            val am = context.getSystemService(AudioManager::class.java) ?: return
            communicationModeActive = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
            focusRequest = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
            am.mode = AudioManager.MODE_NORMAL
            Log.d(TAG, "exitCommunicationMode restored MODE_NORMAL")
        } catch (e: Exception) {
            Log.w(TAG, "Error exiting communication mode: ${e.message}")
        }
    }

    fun release() {
        exitCommunicationMode()
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }

    private companion object {
        const val TAG = "GameFeedbackAudio"
    }
}
