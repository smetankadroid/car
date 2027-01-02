package com.rk3326.carlauncher.core.speedcam

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

/**
 * Loads either the user-imported `speedcam.txt` (persisted under `filesDir/speedcam_user.txt`),
 * the bundled Russia OpenSpeedcam database (`assets/speedcam_ru.dat`),
 * or falls back to the tiny built-in demo dataset if the asset is unavailable.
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
            val parsed = runCatching {
                userFile.bufferedReader(Charsets.UTF_8).use { reader -> SpeedcamParser.parse(reader) }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                val filtered = parsed.filter { it.type.isCamera }.ifEmpty { parsed }
                _index.value = SpeedcamSpatialIndex(filtered)
                _datasetInfo.value = SpeedcamDatasetInfo(
                    count = filtered.size,
                    sourceName = savedName ?: "speedcam_user.txt",
                    isUserImported = true,
                )
                return@withContext
            }
        }
        loadDefaultDataset()
    }

    suspend fun importFromUri(uri: Uri): Result<SpeedcamDatasetInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "speedcam.txt"
            val tempFile = File(context.filesDir, "speedcam_user.txt.tmp")
            try {
                context.contentResolver.openInputStream(uri)?.use { raw ->
                    val buffered = BufferedInputStream(raw)
                    buffered.mark(2)
                    val b0 = buffered.read()
                    val b1 = buffered.read()
                    buffered.reset()
                    val isGzip = (b0 == 0x1F && b1 == 0x8B) ||
                        displayName.endsWith(".gz", ignoreCase = true)
                    val decoded = if (isGzip) GZIPInputStream(buffered) else buffered
                    decoded.use { inStream ->
                        tempFile.outputStream().buffered().use { outStream ->
                            inStream.copyTo(outStream)
                        }
                    }
                } ?: error("Не удалось открыть выбранный файл")

                val parsed = tempFile.bufferedReader(Charsets.UTF_8).use { reader ->
                    SpeedcamParser.parse(reader)
                }
                require(parsed.isNotEmpty()) { "В файле не найдено валидных записей камер" }
                val filtered = parsed.filter { it.type.isCamera }.ifEmpty { parsed }

                if (userFile.exists()) userFile.delete()
                if (!tempFile.renameTo(userFile)) {
                    tempFile.copyTo(userFile, overwrite = true)
                    tempFile.delete()
                }

                val info = SpeedcamDatasetInfo(
                    count = filtered.size,
                    sourceName = displayName,
                    isUserImported = true,
                )
                _index.value = SpeedcamSpatialIndex(filtered)
                _datasetInfo.value = info
                info
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                throw e
            }
        }
    }

    suspend fun importFromBytes(bytes: ByteArray, displayName: String): Result<SpeedcamDatasetInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(bytes.isNotEmpty()) { "Файл пустой" }
                val cleanName = displayName.trim().ifBlank { "speedcam.txt" }
                val tempFile = File(context.filesDir, "speedcam_user.txt.tmp")
                try {
                    val buffered = BufferedInputStream(bytes.inputStream())
                    buffered.mark(2)
                    val b0 = buffered.read()
                    val b1 = buffered.read()
                    buffered.reset()
                    val isGzip = (b0 == 0x1F && b1 == 0x8B) ||
                        cleanName.endsWith(".gz", ignoreCase = true)
                    val decoded = if (isGzip) GZIPInputStream(buffered) else buffered
                    decoded.use { inStream ->
                        tempFile.outputStream().buffered().use { outStream ->
                            inStream.copyTo(outStream)
                        }
                    }

                    val parsed = tempFile.bufferedReader(Charsets.UTF_8).use { reader ->
                        SpeedcamParser.parse(reader)
                    }
                    require(parsed.isNotEmpty()) { "В файле не найдено валидных записей камер" }
                    val filtered = parsed.filter { it.type.isCamera }.ifEmpty { parsed }

                    if (userFile.exists()) userFile.delete()
                    if (!tempFile.renameTo(userFile)) {
                        tempFile.copyTo(userFile, overwrite = true)
                        tempFile.delete()
                    }

                    val info = SpeedcamDatasetInfo(
                        count = filtered.size,
                        sourceName = cleanName,
                        isUserImported = true,
                    )
                    _index.value = SpeedcamSpatialIndex(filtered)
                    _datasetInfo.value = info
                    info
                } catch (e: Exception) {
                    if (tempFile.exists()) tempFile.delete()
                    throw e
                }
            }
        }

    suspend fun clearImportedDataset() = withContext(Dispatchers.IO) {
        if (userFile.exists()) userFile.delete()
        loadDefaultDataset()
    }

    private fun loadDefaultDataset() {
        val assetParsed = runCatching {
            context.assets.open(DEFAULT_ASSET_NAME).use { raw ->
                val buffered = BufferedInputStream(raw)
                buffered.mark(2)
                val b0 = buffered.read()
                val b1 = buffered.read()
                buffered.reset()
                val decoded = if (b0 == 0x1F && b1 == 0x8B) GZIPInputStream(buffered) else buffered
                decoded.use { stream ->
                    InputStreamReader(stream, Charsets.UTF_8).use { reader ->
                        SpeedcamParser.parse(reader)
                    }
                }
            }
        }.getOrNull()

        if (!assetParsed.isNullOrEmpty()) {
            val filtered = assetParsed.filter { it.type.isCamera }.ifEmpty { assetParsed }
            _index.value = SpeedcamSpatialIndex(filtered)
            _datasetInfo.value = SpeedcamDatasetInfo(
                count = filtered.size,
                sourceName = "База РФ (OpenSpeedcam)",
                isUserImported = false,
            )
            return
        }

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
        private const val DEFAULT_ASSET_NAME = "speedcam_ru.dat"

        // Bundled fallback demo cameras (Moscow center/Tverskaya/Garden Ring + Leningradskiy + SPb Nevsky)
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
