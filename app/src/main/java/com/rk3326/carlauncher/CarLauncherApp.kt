package com.rk3326.carlauncher

import android.app.Application
import com.rk3326.carlauncher.core.lyrics.LrcLibClient
import com.rk3326.carlauncher.core.lyrics.LyricsDiskCache
import com.rk3326.carlauncher.core.lyrics.LyricsRepository
import com.rk3326.carlauncher.core.map.OfflineMapManager
import com.rk3326.carlauncher.core.navigation.RoutingClient
import com.rk3326.carlauncher.core.navigation.VoiceNavigator
import com.rk3326.carlauncher.core.radio.FmRadioController
import com.rk3326.carlauncher.core.speedcam.SpeedcamAlertEngine
import com.rk3326.carlauncher.core.speedcam.SpeedcamRepository
import com.rk3326.carlauncher.core.speedcam.SpeedcamSoundPlayer
import com.rk3326.carlauncher.core.system.BrightnessController
import com.rk3326.carlauncher.core.system.ClockTicker
import com.rk3326.carlauncher.core.system.LauncherPreferences
import com.rk3326.carlauncher.core.system.VolumeController
import com.rk3326.carlauncher.core.weather.WeatherRepository
import com.rk3326.carlauncher.core.yandex.MusicRepository
import com.rk3326.carlauncher.core.yandex.YandexMusicApiClient
import com.rk3326.carlauncher.core.yandex.YandexMusicRepository
import com.rk3326.carlauncher.core.cache.TrackCache
import com.rk3326.carlauncher.core.system.NetworkMonitor
import com.rk3326.carlauncher.core.update.UpdateChecker
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(app: Application) {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val preferences = LauncherPreferences(app)
    val volumeController = VolumeController(app)
    val brightnessController = BrightnessController(app)
    val clockTicker = ClockTicker(app)

    val yandexApiClient = YandexMusicApiClient(httpClient)
    val musicRepository: MusicRepository = YandexMusicRepository(yandexApiClient)

    val networkMonitor = NetworkMonitor(app).also { it.register() }
    val trackCache = TrackCache(app, initialLimitMb = 2048)
    val updateChecker = UpdateChecker(app, httpClient)

    val lyricsDiskCache = LyricsDiskCache(File(app.filesDir, "lyrics_cache"), maxEntries = 200)
    val lrcLibClient = LrcLibClient(httpClient)
    val lyricsRepository = LyricsRepository(lyricsDiskCache, lrcLibClient)

    val routingClient = RoutingClient(httpClient)
    val voiceNavigator = VoiceNavigator(app)
    val offlineMapManager = OfflineMapManager(app)

    val weatherRepository = WeatherRepository(app, httpClient)
    val fmRadioController = FmRadioController(app)

    val speedcamRepository = SpeedcamRepository(app)
    val speedcamAlertEngine = SpeedcamAlertEngine()
    val speedcamSoundPlayer = SpeedcamSoundPlayer(app)
}

class CarLauncherApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        container.networkMonitor.unregister()
        container.trackCache.release()
        container.speedcamSoundPlayer.release()
        container.voiceNavigator.release()
        super.onTerminate()
    }
}
