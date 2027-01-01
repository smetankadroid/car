package com.rk3326.carlauncher.core.navigation

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Zero-dependency Russian voice navigator backed by Android's built-in [TextToSpeech].
 */
class VoiceNavigator(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private var lastAnnouncedKey: String = ""

    init {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val result = tts?.setLanguage(Locale("ru", "RU"))
                    isReady = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                    tts?.setSpeechRate(1.05f)
                }
            }
        }
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        if (_isMuted.value) {
            runCatching { tts?.stop() }
        }
    }

    fun resetRouteAnnouncements() {
        lastAnnouncedKey = ""
    }

    fun announceRouteStart(distanceMeters: Double, durationSeconds: Double) {
        lastAnnouncedKey = ""
        val kmText = if (distanceMeters >= 1000) {
            val km = String.format(Locale.US, "%.1f", distanceMeters / 1000.0).replace('.', ',')
            "$km километра"
        } else {
            "${distanceMeters.toInt()} метров"
        }
        val min = (durationSeconds / 60.0).toInt().coerceAtLeast(1)
        speak("Маршрут построен. Расстояние $kmText, примерно $min минут.")
    }

    fun announceStepIfNeeded(step: RouteStep?, distanceMeters: Int) {
        step ?: return
        if (step.maneuver == ManeuverType.DEPART || step.maneuver == ManeuverType.ARRIVE) return
        val stepId = "${step.targetLat},${step.targetLon}:${step.maneuver.name}"
        when {
            distanceMeters in 1..65 -> {
                val key = "$stepId|now"
                if (key != lastAnnouncedKey) {
                    lastAnnouncedKey = key
                    speak(step.instructionRu)
                }
            }
            distanceMeters in 150..230 -> {
                val key = "$stepId|far"
                if (key != lastAnnouncedKey) {
                    lastAnnouncedKey = key
                    val rounded = ((distanceMeters + 25) / 50) * 50
                    speak("Через $rounded метров ${step.instructionRu.lowercase(Locale("ru", "RU"))}")
                }
            }
        }
    }

    fun announceArrival() {
        lastAnnouncedKey = ""
        speak("Вы прибыли в пункт назначения.")
    }

    fun speak(text: String) {
        if (_isMuted.value || !isReady) return
        runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav_${System.currentTimeMillis()}")
        }
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
