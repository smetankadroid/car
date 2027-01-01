package com.rk3326.carlauncher

import android.Manifest
import android.os.Bundle
import android.view.KeyEvent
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

        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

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
                val granted = result.values.any { it }
                if (granted) {
                    viewModel.onLocationPermissionGranted()
                    viewModel.showToast("Доступ к GPS получен")
                } else {
                    viewModel.showToast("Без GPS-разрешения карта и камеры работают в демо-режиме")
                }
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
                    onPickSpeedcamFile = {
                        speedcamPicker.launch(
                            arrayOf("text/plain", "text/*", "application/octet-stream", "*/*"),
                        )
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBars(viewModel.settings.value.fullscreenImmersive)
        viewModel.applyWindowBrightness(window)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> {
                viewModel.togglePlayPause()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                viewModel.audioController.play()
                true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                viewModel.audioController.pause()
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

    private fun applySystemBars(fullscreen: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
