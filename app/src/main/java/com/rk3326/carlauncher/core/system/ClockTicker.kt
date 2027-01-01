package com.rk3326.carlauncher.core.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ClockState(
    val timeText: String,
    val dateText: String,
)

/**
 * Minute-aligned clock ticker driven by system broadcasts (`ACTION_TIME_TICK`),
 * avoiding per-second polling or unnecessary recompositions on RK3326.
 */
class ClockTicker(context: Context) {
    private val appContext = context.applicationContext
    private val ruLocale = Locale("ru", "RU")
    private val timeFormat = SimpleDateFormat("HH:mm", ruLocale)
    private val dateFormat = SimpleDateFormat("EEE, d MMM", ruLocale)

    private val _state = MutableStateFlow(currentSnapshot())
    val state: StateFlow<ClockState> = _state.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            _state.value = currentSnapshot()
        }
    }

    private var registered = false

    fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(receiver, filter)
        }
        registered = true
        _state.value = currentSnapshot()
    }

    fun unregister() {
        if (!registered) return
        runCatching { appContext.unregisterReceiver(receiver) }
        registered = false
    }

    fun refreshNow() {
        _state.value = currentSnapshot()
    }

    private fun currentSnapshot(): ClockState {
        val now = Date()
        return ClockState(
            timeText = timeFormat.format(now),
            dateText = dateFormat.format(now).replace(".", "").lowercase(ruLocale),
        )
    }
}
