package com.rk3326.carlauncher.core.navigation

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs

/**
 * Zero-dependency Russian voice navigator backed by Android's built-in [TextToSpeech],
 * with natural Russian declensions, 3 distance thresholds, chained maneuvers, and reroute alerts.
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
                    val result = tts?.setLanguage(RU_LOCALE)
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
        val distText = if (distanceMeters >= 1000.0) {
            formatKmRu(distanceMeters / 1000.0)
        } else {
            formatMetersRu(distanceMeters.toInt().coerceAtLeast(10))
        }
        val min = (durationSeconds / 60.0).toInt().coerceAtLeast(1)
        speak("Маршрут построен. Расстояние $distText, примерно ${formatMinutesRu(min)}.")
    }

    fun announceRerouted() {
        lastAnnouncedKey = ""
        speak("Маршрут перестроен.")
    }

    fun announceStepIfNeeded(
        step: RouteStep?,
        distanceMeters: Int,
        followingStep: RouteStep? = null,
        followingGapMeters: Int = 0,
    ) {
        step ?: return
        if (step.maneuver == ManeuverType.DEPART || step.maneuver == ManeuverType.ARRIVE) return
        val stepId = "${step.shapeIndex}:${step.targetLat},${step.targetLon}:${step.maneuver.name}"
        val phrase = step.verbalInstructionRu.ifBlank { step.instructionRu }.trim()
        val loweredPhrase = phrase.replaceFirstChar { it.lowercase(RU_LOCALE) }

        when {
            distanceMeters in 1..65 -> {
                val key = "$stepId|now"
                if (key != lastAnnouncedKey) {
                    lastAnnouncedKey = key
                    val chainSuffix = if (
                        followingStep != null &&
                        followingStep.maneuver != ManeuverType.ARRIVE &&
                        followingStep.maneuver != ManeuverType.DEPART &&
                        followingGapMeters in 1..150
                    ) {
                        ", а затем ${followingStep.instructionRu.lowercase(RU_LOCALE)}"
                    } else {
                        ""
                    }
                    speak("$phrase$chainSuffix")
                }
            }
            distanceMeters in 170..260 -> {
                val key = "$stepId|mid"
                if (key != lastAnnouncedKey) {
                    lastAnnouncedKey = key
                    val rounded = ((distanceMeters + 25) / 50) * 50
                    speak("Через ${formatMetersRu(rounded)} $loweredPhrase")
                }
            }
            distanceMeters in 450..600 && step.distanceMeters >= 700.0 -> {
                val key = "$stepId|far"
                if (key != lastAnnouncedKey) {
                    lastAnnouncedKey = key
                    speak("Через 500 метров $loweredPhrase")
                }
            }
        }
    }

    fun announceArrival() {
        lastAnnouncedKey = ""
        speak("Вы прибыли в пункт назначения.")
    }

    fun announceWaypointAdded(name: String) {
        val clean = name.trim()
        if (clean.isNotEmpty() && !clean.startsWith("Определение")) {
            speak("Добавлена промежуточная точка.")
        } else {
            speak("Добавлена остановка по пути.")
        }
    }

    fun announceWaypointPassed() {
        speak("Промежуточная точка пройдена.")
    }

    fun announceSpeedcam(speedLimitKmh: Int, distanceMeters: Int) {
        if (speedLimitKmh <= 0) return
        val rounded = ((distanceMeters + 25) / 50) * 50
        val text = if (rounded >= 200) {
            "Через ${formatMetersRu(rounded)} камера на $speedLimitKmh, снизьте скорость."
        } else {
            "Впереди камера на $speedLimitKmh, снизьте скорость."
        }
        speak(text)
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

    private fun formatMinutesRu(minutes: Int): String {
        val m = abs(minutes)
        val mod100 = m % 100
        val mod10 = m % 10
        val word = when {
            mod100 in 11..14 -> "минут"
            mod10 == 1 -> "минута"
            mod10 in 2..4 -> "минуты"
            else -> "минут"
        }
        return "$minutes $word"
    }

    private fun formatMetersRu(meters: Int): String {
        val m = abs(meters)
        val mod100 = m % 100
        val mod10 = m % 10
        val word = when {
            mod100 in 11..14 -> "метров"
            mod10 == 1 -> "метр"
            mod10 in 2..4 -> "метра"
            else -> "метров"
        }
        return "$meters $word"
    }

    private fun formatKmRu(km: Double): String {
        val rounded = (km * 10.0).toInt() / 10.0
        val isWhole = abs(rounded - rounded.toInt()) < 0.05
        return if (isWhole) {
            val whole = rounded.toInt()
            val mod100 = abs(whole) % 100
            val mod10 = abs(whole) % 10
            val word = when {
                mod100 in 11..14 -> "километров"
                mod10 == 1 -> "километр"
                mod10 in 2..4 -> "километра"
                else -> "километров"
            }
            "$whole $word"
        } else {
            val formatted = String.format(Locale.US, "%.1f", rounded).replace('.', ',')
            "$formatted километра"
        }
    }

    companion object {
        private val RU_LOCALE = Locale("ru", "RU")
    }
}
