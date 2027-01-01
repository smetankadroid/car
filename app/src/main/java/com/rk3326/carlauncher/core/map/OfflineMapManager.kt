package com.rk3326.carlauncher.core.map

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.util.concurrent.ConcurrentHashMap

data class OfflineRegionInfo(
    val id: Long,
    val name: String,
    val styleLabel: String,
    val isDay: Boolean,
    val completedResources: Long,
    val requiredResources: Long,
    val sizeBytes: Long,
    val isComplete: Boolean,
    val isDownloading: Boolean,
)

data class OfflineRegionPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val southLat: Double,
    val westLon: Double,
    val northLat: Double,
    val eastLon: Double,
    val minZoom: Double,
    val maxZoom: Double,
) {
    companion object {
        val ORENBURG_CITY = OfflineRegionPreset(
            id = "orenburg_city",
            title = "Оренбург и пригород",
            subtitle = "Зум 8–15, быстро (~15–30 МБ)",
            southLat = 51.62,
            westLon = 54.82,
            northLat = 51.96,
            eastLon = 55.42,
            minZoom = 8.0,
            maxZoom = 15.0,
        )
        val ORENBURG_OBLAST = OfflineRegionPreset(
            id = "orenburg_oblast",
            title = "Оренбургская область",
            subtitle = "Основные трассы и города, зум 7–13",
            southLat = 50.50,
            westLon = 50.70,
            northLat = 54.45,
            eastLon = 61.75,
            minZoom = 7.0,
            maxZoom = 13.0,
        )
        val MOSCOW_MO = OfflineRegionPreset(
            id = "moscow_mo",
            title = "Москва и МО",
            subtitle = "Зум 8–13",
            southLat = 55.05,
            westLon = 36.20,
            northLat = 56.45,
            eastLon = 38.95,
            minZoom = 8.0,
            maxZoom = 13.0,
        )
        val ALL = listOf(ORENBURG_CITY, ORENBURG_OBLAST, MOSCOW_MO)
    }
}

/**
 * Manages offline vector tile packs via MapLibre Native's [OfflineManager]
 * for OpenFreeMap dark/day styles so maps stay available on highways without cellular signal.
 */
class OfflineMapManager(context: Context) {
    private val appContext = context.applicationContext
    private val offlineRegionsCache = ConcurrentHashMap<Long, OfflineRegion>()

    private val _regions = MutableStateFlow<List<OfflineRegionInfo>>(emptyList())
    val regions: StateFlow<List<OfflineRegionInfo>> = _regions.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private fun manager(): OfflineManager {
        MapLibre.getInstance(appContext)
        return OfflineManager.getInstance(appContext).apply {
            setOfflineMapboxTileCountLimit(50_000L)
            runPackDatabaseAutomatically(true)
        }
    }

    fun refreshRegions() {
        runCatching {
            manager().listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val list = offlineRegions.orEmpty()
                    offlineRegionsCache.clear()
                    if (list.isEmpty()) {
                        _regions.value = emptyList()
                        return
                    }
                    val collected = ArrayList<OfflineRegionInfo>(list.size)
                    var remaining = list.size
                    for (region in list) {
                        offlineRegionsCache[region.id] = region
                        val (name, isDay) = parseMetadata(region.metadata)
                        val styleLabel = if (isDay) "Дневная вектор" else "Тёмная вектор"
                        region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                            override fun onStatus(status: OfflineRegionStatus?) {
                                synchronized(collected) {
                                    collected.add(
                                        statusToInfo(
                                            id = region.id,
                                            name = name,
                                            styleLabel = styleLabel,
                                            isDay = isDay,
                                            status = status,
                                        ),
                                    )
                                    remaining--
                                    if (remaining <= 0) {
                                        _regions.value = collected.sortedBy { it.name }
                                    }
                                }
                            }

                            override fun onError(error: String?) {
                                synchronized(collected) {
                                    collected.add(
                                        OfflineRegionInfo(
                                            id = region.id,
                                            name = name,
                                            styleLabel = styleLabel,
                                            isDay = isDay,
                                            completedResources = 0L,
                                            requiredResources = 0L,
                                            sizeBytes = 0L,
                                            isComplete = false,
                                            isDownloading = false,
                                        ),
                                    )
                                    remaining--
                                    if (remaining <= 0) {
                                        _regions.value = collected.sortedBy { it.name }
                                    }
                                }
                            }
                        })
                    }
                }

                override fun onError(error: String) {
                    _statusMessage.value = "Ошибка списка регионов: $error"
                }
            })
        }.onFailure { err ->
            _statusMessage.value = "Офлайн-хранилище недоступно: ${err.message}"
        }
    }

    fun downloadRegion(
        name: String,
        southLat: Double,
        westLon: Double,
        northLat: Double,
        eastLon: Double,
        minZoom: Double,
        maxZoom: Double,
        isDay: Boolean,
        pixelRatio: Float = 1.0f,
        onFinished: (Boolean, String) -> Unit = { _, _ -> },
    ) {
        val styleUrl = if (isDay) {
            MapLibreMapController.OPENFREEMAP_DAY_STYLE_URL
        } else {
            MapLibreMapController.OPENFREEMAP_DARK_STYLE_URL
        }
        val styleLabel = if (isDay) "Дневная вектор" else "Тёмная вектор"

        runCatching {
            val bounds = LatLngBounds.Builder()
                .include(LatLng(northLat, eastLon))
                .include(LatLng(southLat, westLon))
                .build()
            val definition = OfflineTilePyramidRegionDefinition(
                styleUrl,
                bounds,
                minZoom,
                maxZoom,
                pixelRatio,
            )
            val metadata = encodeMetadata(name = name, isDay = isDay)

            manager().createOfflineRegion(
                definition,
                metadata,
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(region: OfflineRegion) {
                        offlineRegionsCache[region.id] = region
                        upsertInfo(
                            OfflineRegionInfo(
                                id = region.id,
                                name = name,
                                styleLabel = styleLabel,
                                isDay = isDay,
                                completedResources = 0L,
                                requiredResources = 0L,
                                sizeBytes = 0L,
                                isComplete = false,
                                isDownloading = true,
                            ),
                        )
                        _statusMessage.value = "Загрузка: $name ($styleLabel)…"
                        var completedNotified = false

                        region.setObserver(object : OfflineRegion.OfflineRegionObserver {
                            override fun onStatusChanged(status: OfflineRegionStatus) {
                                upsertInfo(
                                    statusToInfo(
                                        id = region.id,
                                        name = name,
                                        styleLabel = styleLabel,
                                        isDay = isDay,
                                        status = status,
                                    ),
                                )
                                if (status.isComplete && !completedNotified) {
                                    completedNotified = true
                                    region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                    _statusMessage.value = "Скачано: $name"
                                    onFinished(true, "Скачано: $name")
                                }
                            }

                            override fun onError(error: OfflineRegionError) {
                                _statusMessage.value = "Ошибка загрузки ($name): ${error.message}"
                            }

                            override fun mapboxTileCountLimitExceeded(limit: Long) {
                                region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                _statusMessage.value = "Превышен лимит тайлов ($limit) для $name"
                                onFinished(false, "Превышен лимит тайлов ($limit)")
                            }
                        })
                        region.setDownloadState(OfflineRegion.STATE_ACTIVE)
                    }

                    override fun onError(error: String) {
                        val msg = "Не удалось создать регион: $error"
                        _statusMessage.value = msg
                        onFinished(false, msg)
                    }
                },
            )
        }.onFailure { err ->
            val msg = "Ошибка старта загрузки: ${err.message}"
            _statusMessage.value = msg
            onFinished(false, msg)
        }
    }

    fun deleteRegion(regionId: Long, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        val cached = offlineRegionsCache[regionId]
        val deleteAction: (OfflineRegion) -> Unit = { region ->
            region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                override fun onDelete() {
                    offlineRegionsCache.remove(regionId)
                    _regions.value = _regions.value.filterNot { it.id == regionId }
                    _statusMessage.value = "Регион удалён"
                    onResult(true, "Регион удалён")
                }

                override fun onError(error: String) {
                    val msg = "Не удалось удалить: $error"
                    _statusMessage.value = msg
                    onResult(false, msg)
                }
            })
        }

        if (cached != null) {
            deleteAction(cached)
            return
        }
        runCatching {
            manager().getOfflineRegion(regionId, object : OfflineManager.GetOfflineRegionCallback {
                override fun onRegion(offlineRegion: OfflineRegion) {
                    deleteAction(offlineRegion)
                }

                override fun onRegionNotFound() {
                    refreshRegions()
                    onResult(false, "Регион не найден")
                }

                override fun onError(error: String) {
                    onResult(false, "Ошибка: $error")
                }
            })
        }.onFailure { err ->
            onResult(false, "Ошибка удаления: ${err.message}")
        }
    }

    fun clearAmbientCache(onResult: (Boolean) -> Unit) {
        runCatching {
            manager().clearAmbientCache(object : OfflineManager.FileSourceCallback {
                override fun onSuccess() {
                    _statusMessage.value = "Временный кэш очищен"
                    onResult(true)
                }

                override fun onError(message: String) {
                    _statusMessage.value = "Ошибка очистки кэша: $message"
                    onResult(false)
                }
            })
        }.onFailure {
            onResult(false)
        }
    }

    private fun statusToInfo(
        id: Long,
        name: String,
        styleLabel: String,
        isDay: Boolean,
        status: OfflineRegionStatus?,
    ): OfflineRegionInfo = OfflineRegionInfo(
        id = id,
        name = name,
        styleLabel = styleLabel,
        isDay = isDay,
        completedResources = status?.completedResourceCount ?: 0L,
        requiredResources = status?.requiredResourceCount ?: 0L,
        sizeBytes = status?.completedResourceSize ?: 0L,
        isComplete = status?.isComplete ?: false,
        isDownloading = status?.downloadState == OfflineRegion.STATE_ACTIVE && status.isComplete.not(),
    )

    private fun upsertInfo(info: OfflineRegionInfo) {
        val current = _regions.value.toMutableList()
        val idx = current.indexOfFirst { it.id == info.id }
        if (idx >= 0) current[idx] = info else current.add(info)
        _regions.value = current.sortedBy { it.name }
    }

    private fun encodeMetadata(name: String, isDay: Boolean): ByteArray {
        val json = JSONObject().apply {
            put("name", name)
            put("isDay", isDay)
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    private fun parseMetadata(bytes: ByteArray?): Pair<String, Boolean> {
        if (bytes == null || bytes.isEmpty()) return "Регион" to false
        return runCatching {
            val obj = JSONObject(String(bytes, Charsets.UTF_8))
            val name = obj.optString("name", "Регион").ifBlank { "Регион" }
            val isDay = obj.optBoolean("isDay", false)
            name to isDay
        }.getOrDefault("Регион" to false)
    }
}
