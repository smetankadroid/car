package com.rk3326.carlauncher.core.radio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Bridges stock head-unit FM radio apps via:
 * 1) Known MCU BroadcastReceiver actions (FYT/SYU, Topway/TS, MTC/HCT, XYAUTO, Android FM) + custom user mapping
 * 2) Vendor broadcast commands and hardware media keys for transport controls
 * 3) Live broadcast scanner buffer for diagnosing undocumented head-unit firmwares
 */
class FmRadioController(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(FmRadioState())
    val state: StateFlow<FmRadioState> = _state.asStateFlow()

    private val _capturedEvents = MutableStateFlow<List<CapturedBroadcastEvent>>(emptyList())
    val capturedEvents: StateFlow<List<CapturedBroadcastEvent>> = _capturedEvents.asStateFlow()

    private var customMapping: CustomRadioMapping = CustomRadioMapping()
    private var receiverRegistered = false
    private var registeredCustomAction: String = ""

    private val broadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val extrasMap = LinkedHashMap<String, Any?>()
            val extrasStringMap = LinkedHashMap<String, String>()
            val bundle = intent.extras
            if (bundle != null) {
                for (key in bundle.keySet()) {
                    @Suppress("DEPRECATION")
                    val value = bundle.get(key)
                    extrasMap[key] = value
                    extrasStringMap[key] = value?.toString() ?: "null"
                }
            }

            val parsed = FmRadioBroadcastParser.parseBroadcast(action, extrasMap, customMapping)
            val event = CapturedBroadcastEvent(
                timestampMs = System.currentTimeMillis(),
                action = action,
                extras = extrasStringMap,
                parsedFrequency = parsed?.frequencyLabel,
                parsedStation = parsed?.stationName,
            )
            _capturedEvents.update { prev -> (listOf(event) + prev).take(MAX_CAPTURED_EVENTS) }

            if (parsed != null) {
                _state.update { curr ->
                    curr.copy(
                        frequencyLabel = parsed.frequencyLabel ?: curr.frequencyLabel,
                        frequencyKhz = parsed.frequencyKhz ?: curr.frequencyKhz,
                        stationName = parsed.stationName ?: curr.stationName,
                        band = parsed.band ?: curr.band,
                        isMuted = parsed.isMuted ?: curr.isMuted,
                        isActive = parsed.isActive ?: true,
                        sourceDriver = parsed.driver,
                        lastUpdatedMs = System.currentTimeMillis(),
                    )
                }
            }
        }
    }

    fun register() {
        registerReceiverInternal()
    }

    fun unregister() {
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(broadcastReceiver) }
            receiverRegistered = false
        }
    }

    fun setStockRadioPackage(packageName: String) {
        _state.update { it.copy(stockRadioPackage = packageName.trim()) }
    }

    fun setCustomMapping(mapping: CustomRadioMapping) {
        val actionChanged = mapping.listenAction != customMapping.listenAction
        customMapping = mapping
        if (receiverRegistered && actionChanged) {
            runCatching { appContext.unregisterReceiver(broadcastReceiver) }
            receiverRegistered = false
            registerReceiverInternal()
        }
    }

    private fun registerReceiverInternal() {
        if (receiverRegistered) return
        val filter = IntentFilter()
        FmRadioBroadcastParser.KNOWN_RADIO_ACTIONS.forEach { filter.addAction(it) }
        val customAct = customMapping.listenAction.trim()
        if (customAct.isNotEmpty()) {
            filter.addAction(customAct)
        }
        registeredCustomAction = customAct
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                broadcastReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiverRegistered = true
        }
    }

    fun nextStation() {
        if (customMapping.nextAction.isNotBlank()) {
            sendBroadcastAction(customMapping.nextAction)
            return
        }
        sendVendorRadioCommand(command = "next")
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun previousStation() {
        if (customMapping.prevAction.isNotBlank()) {
            sendBroadcastAction(customMapping.prevAction)
            return
        }
        sendVendorRadioCommand(command = "prev")
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    fun togglePlayPause() {
        if (customMapping.toggleAction.isNotBlank()) {
            sendBroadcastAction(customMapping.toggleAction)
            _state.update { it.copy(isActive = !it.isActive, isMuted = it.isActive) }
            return
        }
        val nextMuted = !_state.value.isMuted
        _state.update { it.copy(isMuted = nextMuted, isActive = !nextMuted) }
        sendVendorRadioCommand(command = if (nextMuted) "pause" else "play")
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    fun muteOrPause() {
        if (customMapping.toggleAction.isNotBlank() && _state.value.isActive) {
            sendBroadcastAction(customMapping.toggleAction)
        } else {
            sendVendorRadioCommand(command = "pause")
            dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        }
        _state.update { it.copy(isActive = false, isMuted = true) }
    }

    fun openStockRadioApp(): Boolean {
        val pkg = _state.value.stockRadioPackage
        if (pkg.isBlank()) return false
        return runCatching {
            val intent = appContext.packageManager.getLaunchIntentForPackage(pkg) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun clearCapturedEvents() {
        _capturedEvents.value = emptyList()
    }

    fun simulateTestBroadcast() {
        val extras = mapOf(
            "freq" to 104200,
            "ps" to "Европа Плюс",
            "band" to "FM",
            "playing" to true,
        )
        val parsed = FmRadioBroadcastParser.parseBroadcast("com.syu.radio.update", extras, customMapping)
        val event = CapturedBroadcastEvent(
            timestampMs = System.currentTimeMillis(),
            action = "com.syu.radio.update",
            extras = extras.mapValues { it.value.toString() },
            parsedFrequency = parsed?.frequencyLabel,
            parsedStation = parsed?.stationName,
        )
        _capturedEvents.update { prev -> (listOf(event) + prev).take(MAX_CAPTURED_EVENTS) }
        if (parsed != null) {
            _state.update { curr ->
                curr.copy(
                    frequencyLabel = parsed.frequencyLabel ?: curr.frequencyLabel,
                    frequencyKhz = parsed.frequencyKhz ?: curr.frequencyKhz,
                    stationName = parsed.stationName ?: curr.stationName,
                    band = parsed.band ?: "FM",
                    isActive = true,
                    isMuted = false,
                    sourceDriver = "Тест (FYT/SYU)",
                    lastUpdatedMs = System.currentTimeMillis(),
                )
            }
        }
    }

    private fun sendBroadcastAction(action: String) {
        runCatching {
            appContext.sendBroadcast(Intent(action.trim()))
        }
    }

    private fun sendVendorRadioCommand(command: String) {
        val driver = _state.value.sourceDriver
        val actions = when (driver) {
            "FYT/SYU" -> when (command) {
                "next" -> listOf("com.syu.radio.next", "com.syu.ms.next")
                "prev" -> listOf("com.syu.radio.prev", "com.syu.ms.prev")
                "pause" -> listOf("com.syu.radio.pause")
                else -> listOf("com.syu.radio.play")
            }
            "MTC/HCT" -> when (command) {
                "next" -> listOf("com.microntek.next")
                "prev" -> listOf("com.microntek.prev")
                "pause" -> listOf("com.microntek.radio.stop")
                else -> listOf("com.microntek.radio.start")
            }
            "Topway/TS" -> when (command) {
                "next" -> listOf("com.ts.MainUI.RADIO_NEXT")
                "prev" -> listOf("com.ts.MainUI.RADIO_PREV")
                else -> emptyList()
            }
            "XYAUTO" -> when (command) {
                "next" -> listOf("com.xyauto.radio.next")
                "prev" -> listOf("com.xyauto.radio.prev")
                else -> emptyList()
            }
            else -> emptyList()
        }
        actions.forEach { sendBroadcastAction(it) }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        runCatching {
            val now = System.currentTimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }

    companion object {
        private const val MAX_CAPTURED_EVENTS = 40
    }
}
