package com.rk3326.carlauncher

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk3326.carlauncher.ui.HomeScreen
import com.rk3326.carlauncher.ui.MainViewModel
import com.rk3326.carlauncher.ui.theme.CarLauncherTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applySystemBars(true)

        setContent {
            val trackColors by viewModel.trackColors.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val brightnessLevel by viewModel.brightnessLevel.collectAsStateWithLifecycle()

            LaunchedEffect(settings.fullscreenImmersive) {
                applySystemBars(settings.fullscreenImmersive)
            }

            LaunchedEffect(brightnessLevel) {
                viewModel.applyWindowBrightness(window)
            }

            val locationLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) { result ->
                viewModel.refreshPermissions()
                val granted = result.values.any { it }
                if (granted) {
                    viewModel.onLocationPermissionGranted()
                    viewModel.showToast("Доступ к GPS получен")
                } else {
                    viewModel.showToast("Без GPS-разрешения карта и камеры работают по последней точке")
                }
            }

            val notificationLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                viewModel.refreshPermissions()
                viewModel.showToast(
                    if (granted) "Уведомления разрешены" else "Уведомления отклонены",
                )
            }

            val speedcamPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                uri?.let { viewModel.importSpeedcamFile(it) }
            }

            CarLauncherTheme(trackColors = trackColors) {
                HomeScreen(
                    viewModel = viewModel,
                    onRequestLocationPermission = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.refreshPermissions()
                        }
                    },
                    onPickSpeedcamFile = {
                        speedcamPicker.launch(
                            arrayOf("text/plain", "text/*", "application/octet-stream", "*/*"),
                        )
                    },
                )
            }
        }
    }

    override fun onPause() {
        viewModel.onAppPaused()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
        viewModel.refreshPermissions()
        viewModel.refreshClock()
        applySystemBars(viewModel.settings.value.fullscreenImmersive)
        viewModel.applyWindowBrightness(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applySystemBars(viewModel.settings.value.fullscreenImmersive)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                viewModel.togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                viewModel.playActiveSource()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                viewModel.pauseActiveSource()
                true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                viewModel.nextTrack(fromUser = true)
                true
            }
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                viewModel.previousTrack()
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    @Suppress("DEPRECATION")
    private fun applySystemBars(fullscreen: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, !fullscreen)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
