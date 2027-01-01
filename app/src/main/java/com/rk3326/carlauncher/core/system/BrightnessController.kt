package com.rk3326.carlauncher.core.system

import android.content.Context
import android.provider.Settings
import android.view.Window
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

enum class BrightnessPreset(val labelRu: String, val level: Float) {
    DAY("День", 1.0f),
    EVENING("Вечер", 0.55f),
    NIGHT("Ночь", 0.20f),
}

/**
 * Controls screen brightness across three layers so it works reliably on Chinese RK3326 head units
 * whose MCU sometimes ignores system `SCREEN_BRIGHTNESS`:
 * 1. `Settings.System.SCREEN_BRIGHTNESS` (when `WRITE_SETTINGS` permission is granted)
 * 2. `Window.attributes.screenBrightness`
 * 3. Software dim overlay alpha (`dimOverlayAlpha`) up to 0.72f when enabled.
 */
class BrightnessController(context: Context) {
    private val appContext = context.applicationContext

    private val _level = MutableStateFlow(0.85f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _mcuDimEnabled = MutableStateFlow(true)
    val mcuDimEnabled: StateFlow<Boolean> = _mcuDimEnabled.asStateFlow()

    private val _dimOverlayAlpha = MutableStateFlow(0f)
    val dimOverlayAlpha: StateFlow<Float> = _dimOverlayAlpha.asStateFlow()

    fun hasWriteSettingsPermission(): Boolean = Settings.System.canWrite(appContext)

    fun setState(level: Float, mcuDimEnabled: Boolean, window: Window?) {
        val clamped = level.coerceIn(0.05f, 1.0f)
        _level.value = clamped
        _mcuDimEnabled.value = mcuDimEnabled
        updateOverlayAlpha(clamped, mcuDimEnabled)
        applyToSystemAndWindow(clamped, window)
    }

    fun applyWindowOnly(window: Window) {
        val params = window.attributes
        params.screenBrightness = _level.value.coerceIn(0.05f, 1.0f)
        window.attributes = params
    }

    private fun updateOverlayAlpha(level: Float, mcuDimEnabled: Boolean) {
        _dimOverlayAlpha.value = if (!mcuDimEnabled) {
            0f
        } else {
            // Smooth curve: 1.0 -> 0.0 alpha, 0.55 -> 0.30, 0.20 -> 0.58, 0.05 -> 0.70
            ((1.0f - level) * 0.72f).coerceIn(0f, 0.72f)
        }
    }

    private fun applyToSystemAndWindow(level: Float, window: Window?) {
        if (hasWriteSettingsPermission()) {
            runCatching {
                Settings.System.putInt(
                    appContext.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                )
                val sysVal = (level * 255f).roundToInt().coerceIn(5, 255)
                Settings.System.putInt(
                    appContext.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    sysVal,
                )
            }
        }
        window?.let {
            val params = it.attributes
            params.screenBrightness = level
            it.attributes = params
        }
    }
}
