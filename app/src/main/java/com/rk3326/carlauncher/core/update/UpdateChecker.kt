package com.rk3326.carlauncher.core.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.rk3326.carlauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Downloading(val release: ReleaseInfo) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/**
 * Checks GitHub releases and downloads the APK through the system DownloadManager, so the app needs
 * no extra permissions / FileProvider / services: the finished download is installed by tapping the
 * system notification.
 */
class UpdateChecker(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    suspend fun fetchLatest(): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_URL)
                .header("Accept", "application/vnd.github+json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("GitHub: HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                UpdateLogic.parseRelease(body, Build.SUPPORTED_ABIS.toList())
                    ?: error("Не удалось разобрать ответ GitHub")
            }
        }
    }

    fun isNewer(release: ReleaseInfo): Boolean = UpdateLogic.isNewer(release.version, BuildConfig.VERSION_NAME)

    /** Enqueues APK download; returns false if the release has no APK for this device. */
    fun startDownload(release: ReleaseInfo): Boolean {
        val url = release.apkUrl ?: return false
        val name = release.apkName ?: "car-launcher-${release.tag}.apk"
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return false
        val req = DownloadManager.Request(Uri.parse(url))
            .setTitle("Car Launcher ${release.version}")
            .setDescription("Нажмите на уведомление, чтобы установить")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        return runCatching { dm.enqueue(req) }.isSuccess
    }

    companion object {
        const val LATEST_URL = "https://api.github.com/repos/smetankadroid/car/releases/latest"
    }
}
