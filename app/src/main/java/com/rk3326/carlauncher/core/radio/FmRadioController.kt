package com.rk3326.carlauncher.core.radio

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.rk3326.carlauncher.core.system.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

/**
 * Bridges stock head-unit FM radio apps via:
 * 1) Known MCU BroadcastReceiver actions (FYT/SYU, Topway/TS, MTC/HCT, XYAUTO, Android FM) + custom user mapping
 * 2) Active MediaSession metadata/transport controls when NotificationListener access is granted
 * 3) Live broadcast scanner buffer for diagnosing undocumented head-unit firmwares
 */
class FmRadioController(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mediaSessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(FmRadioState())
    val state: StateFlow<FmRadioState> = _state.asStateFlow()

    private val _capturedEvents = MutableStateFlow<List<CapturedBroadcastEvent>>(emptyList())
    val capturedEvents: StateFlow<List<CapturedBroadcastEvent>> = _capturedEvents.asStateFlow()

    private val _activeMediaSessions = MutableStateFlow<List<String>>(emptyList())
    val activeMediaSessions: StateFlow<List<String>> = _activeMediaSessions.asStateFlow()

    private var customMapping: CustomRadioMapping = CustomRadioMapping()
    private var receiverRegistered = false
    private var registeredCustomAction: String = ""
    private var sessionListenerRegistered = false
    private var activeControllers: List<MediaController> = emptyList()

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

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        handleActiveSessionsChanged(controllers.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            syncMediaSessions()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            syncMediaSessions()
        }
    }

    fun register() {
        registerReceiverInternal()
        tryRegisterSessionListener()
    }

    fun unregister() {
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(broadcastReceiver) }
            receiverRegistered = false
        }
        detachSessionControllers()
        if (sessionListenerRegistered) {
            runCatching { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            sessionListenerRegistered = false
        }
    }

    fun setStockRadioPackage(packageName: String) {
        _state.update { it.copy(stockRadioPackage = packageName.trim()) }
        syncMediaSessions()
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

    fun refreshMediaSessions() {
        tryRegisterSessionListener()
        syncMediaSessions()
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

    private fun tryRegisterSessionListener() {
        if (sessionListenerRegistered) return
        if (!PermissionHelper.hasNotificationListenerAccess(appContext)) return
        val mgr = mediaSessionManager ?: return
        val component = ComponentName(appContext, ExternalMediaListenerService::class.java)
        runCatching {
            mgr.addOnActiveSessionsChangedListener(sessionsChangedListener, component, mainHandler)
            sessionListenerRegistered = true
            handleActiveSessionsChanged(mgr.getActiveSessions(component))
        }
    }

    private fun syncMediaSessions() {
        if (!PermissionHelper.hasNotificationListenerAccess(appContext)) {
            _activeMediaSessions.value = emptyList()
            return
        }
        val mgr = mediaSessionManager ?: return
        val component = ComponentName(appContext, ExternalMediaListenerService::class.java)
        runCatching {
            handleActiveSessionsChanged(mgr.getActiveSessions(component))
        }
    }

    private fun handleActiveSessionsChanged(controllers: List<MediaController>) {
        detachSessionControllers()
        activeControllers = controllers.filterNot { it.packageName == appContext.packageName }
        activeControllers.forEach { ctrl ->
            runCatching { ctrl.registerCallback(controllerCallback, mainHandler) }
        }
        _activeMediaSessions.value = activeControllers.map { it.packageName }.distinct()

        val radioController = findTargetRadioController() ?: return
        val meta = radioController.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().trim()
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty().trim()
        val playing = radioController.playbackState?.state == PlaybackState.STATE_PLAYING

        val freqParsed = FmRadioBroadcastParser.normalizeFrequency(title)
            ?: FmRadioBroadcastParser.normalizeFrequency(artist)

        val stationLabel = when {
            artist.isNotBlank() && freqParsed != null && title.contains(freqParsed.first.substringBefore(' ')) -> artist
            title.isNotBlank() -> title
            else -> artist
        }

        if (freqParsed != null || stationLabel.isNotBlank()) {
            _state.update { curr ->
                curr.copy(
                    frequencyLabel = freqParsed?.first ?: curr.frequencyLabel,
                    frequencyKhz = freqParsed?.second ?: curr.frequencyKhz,
                    stationName = stationLabel.ifBlank { curr.stationName },
                    isActive = playing,
                    sourceDriver = "MediaSession",
                    lastUpdatedMs = System.currentTimeMillis(),
                )
            }
        }
    }

    private fun detachSessionControllers() {
        activeControllers.forEach { ctrl ->
            runCatching { ctrl.unregisterCallback(controllerCallback) }
        }
        activeControllers = emptyList()
    }

    private fun findTargetRadioController(): MediaController? {
        val targetPkg = _state.value.stockRadioPackage
        if (targetPkg.isNotBlank()) {
            activeControllers.firstOrNull { it.packageName == targetPkg }?.let { return it }
        }
        return activeControllers.firstOrNull { ctrl ->
            val lower = ctrl.packageName.lowercase(Locale.ROOT)
            lower.contains("radio") || lower.contains("fm")
        }
    }

    fun nextStation() {
        val ctrl = findTargetRadioController()
        if (ctrl != null) {
            runCatching { ctrl.transportControls.skipToNext() }
            return
        }
        if (customMapping.nextAction.isNotBlank()) {
            sendBroadcastAction(customMapping.nextAction)
            return
        }
        sendVendorRadioCommand(command = "next")
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun previousStation() {
        val ctrl = findTargetRadioController()
        if (ctrl != null) {
            runCatching { ctrl.transportControls.skipToPrevious() }
            return
        }
        if (customMapping.prevAction.isNotBlank()) {
            sendBroadcastAction(customMapping.prevAction)
            return
        }
        sendVendorRadioCommand(command = "prev")
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    fun togglePlayPause() {
        val ctrl = findTargetRadioController()
        if (ctrl != null) {
            val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            runCatching {
                if (playing) ctrl.transportControls.pause() else ctrl.transportControls.play()
            }
            _state.update { it.copy(isActive = !playing, isMuted = playing) }
            return
        }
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
        val ctrl = findTargetRadioController()
        if (ctrl != null) {
            runCatching { ctrl.transportControls.pause() }
        } else if (customMapping.toggleAction.isNotBlank() && _state.value.isActive) {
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
