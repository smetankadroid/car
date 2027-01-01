package com.rk3326.carlauncher.core.speedcam

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Loads either the user-imported `speedcam.txt` (persisted under `filesDir/speedcam_user.txt`)
 * or a built-in demo dataset (Moscow Garden Ring / Leningradskiy / SPb NE / demo GPS route).
 */
class SpeedcamRepository(private val context: Context) {

    private val userFile: File = File(context.filesDir, "speedcam_user.txt")

    private val _index = MutableStateFlow(SpeedcamSpatialIndex(emptyList()))
    val index: StateFlow<SpeedcamSpatialIndex> = _index.asStateFlow()

    private val _datasetInfo = MutableStateFlow(
        SpeedcamDatasetInfo(count = 0, sourceName = "Загрузка…", isUserImported = false),
    )
    val datasetInfo: StateFlow<SpeedcamDatasetInfo> = _datasetInfo.asStateFlow()

    suspend fun initialize(savedName: String?) = withContext(Dispatchers.IO) {
        if (userFile.exists() && userFile.length() > 0L) {
            val parsed = runCatching { SpeedcamParser.parse(userFile.readText(Charsets.UTF_8)) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                _index.value = SpeedcamSpatialIndex(parsed)
                _datasetInfo.value = SpeedcamDatasetInfo(
                    count = parsed.size,
                    sourceName = savedName ?: "speedcam_user.txt",
                    isUserImported = true,
                )
                return@withContext
            }
        }
        loadDemoDataset()
    }

    suspend fun importFromUri(uri: Uri): Result<SpeedcamDatasetInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Не удалось открыть выбранный файл")

            val parsed = SpeedcamParser.parse(content)
            require(parsed.isNotEmpty()) { "В файле не найдено валидных записей камер" }

            userFile.writeText(content, Charsets.UTF_8)
            val displayName = queryDisplayName(uri) ?: "speedcam.txt"
            val info = SpeedcamDatasetInfo(
                count = parsed.size,
                sourceName = displayName,
                isUserImported = true,
            )
            _index.value = SpeedcamSpatialIndex(parsed)
            _datasetInfo.value = info
            info
        }
    }

    suspend fun clearImportedDataset() = withContext(Dispatchers.IO) {
        if (userFile.exists()) userFile.delete()
        loadDemoDataset()
    }

    private fun loadDemoDataset() {
        val demo = SpeedcamParser.parse(DEMO_SPEEDCAM_TXT)
        _index.value = SpeedcamSpatialIndex(demo)
        _datasetInfo.value = SpeedcamDatasetInfo(
            count = demo.size,
            sourceName = "Встроенная демо-база",
            isUserImported = false,
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    companion object {
        // Bundled demo cameras (Moscow center/Tverskaya/Garden Ring + Leningradskiy + SPb Nevsky)
        // Aligned directly with the demo GPS route in GpsLocationTracker.
        private val DEMO_SPEEDCAM_TXT = """
            IDX,X,Y,TYPE,SPEED,DIRTYPE,DIRECTION
            # Демо-маршрут: Тверская -> Садовое -> Ленинградский проспект (Москва)
            1001,37.6095,55.7605,1,60,1,322
            1002,37.6012,55.7668,6,60,2,320
            1003,37.5880,55.7745,2,60,1,315
            1004,37.5715,55.7832,1,80,1,310
            1005,37.5520,55.7924,3,80,2,308
            1006,37.5300,55.8020,1,60,0,0
            1007,37.6195,55.7540,4,40,0,0
            # Садовое кольцо
            1008,37.6380,55.7720,1,60,2,90
            1009,37.6520,55.7550,2,60,1,180
            1010,37.6100,55.7310,3,60,2,270
            # Санкт-Петербург (Невский проспект)
            2001,30.3351,59.9343,1,60,2,108
            2002,30.3609,59.9311,6,60,1,105
            2003,30.3150,59.9370,2,40,0,0
        """.trimIndent()
    }
}
