package com.rk3326.carlauncher.core.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VolumeState(
    val current: Int,
    val max: Int,
)

class VolumeController(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<VolumeState> = _state.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == VOLUME_CHANGED_ACTION) {
                _state.value = readState()
            }
        }
    }

    private var registered = false

    fun register() {
        if (registered) return
        val filter = IntentFilter(VOLUME_CHANGED_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            }.onFailure {
                runCatching {
                    appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                }
            }
        } else {
            appContext.registerReceiver(receiver, filter)
        }
        registered = true
        _state.value = readState()
    }

    fun unregister() {
        if (!registered) return
        runCatching { appContext.unregisterReceiver(receiver) }
        registered = false
    }

    fun increment() {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val next = (current + 1).coerceAtMost(max)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        _state.value = VolumeState(current = next, max = max)
    }

    fun decrement() {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val next = (current - 1).coerceAtLeast(0)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        _state.value = VolumeState(current = next, max = max)
    }

    private fun readState(): VolumeState = VolumeState(
        current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC),
        max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1),
    )

    companion object {
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    }
}
