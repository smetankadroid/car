package com.rk3326.carlauncher.core.navigation

import com.rk3326.carlauncher.core.speedcam.GeoMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

@Serializable
data class OsrmRouteResponse(
    val code: String? = null,
    val routes: List<OsrmRouteDto> = emptyList(),
)

@Serializable
data class OsrmRouteDto(
    val distance: Double = 0.0,
    val duration: Double = 0.0,
    val geometry: OsrmGeometryDto? = null,
    val legs: List<OsrmLegDto> = emptyList(),
)

@Serializable
data class OsrmGeometryDto(
    val coordinates: List<List<Double>> = emptyList(),
)

@Serializable
data class OsrmLegDto(
    val steps: List<OsrmStepDto> = emptyList(),
)

@Serializable
data class OsrmStepDto(
    val distance: Double = 0.0,
    val name: String = "",
    val maneuver: OsrmManeuverDto? = null,
)

@Serializable
data class OsrmManeuverDto(
    val type: String = "",
    val modifier: String? = null,
    val location: List<Double> = emptyList(),
)

@Serializable
data class PhotonResponse(
    val features: List<PhotonFeatureDto> = emptyList(),
)

@Serializable
data class PhotonFeatureDto(
    val geometry: PhotonGeometryDto? = null,
    val properties: PhotonPropertiesDto? = null,
)

@Serializable
data class PhotonGeometryDto(
    val coordinates: List<Double> = emptyList(),
)

@Serializable
data class PhotonPropertiesDto(
    val name: String? = null,
    val street: String? = null,
    @SerialName("housenumber") val houseNumber: String? = null,
    val city: String? = null,
    val state: String? = null,
    val country: String? = null,
)

@Serializable
data class NominatimPlaceDto(
    val lat: String? = null,
    val lon: String? = null,
    val name: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    val address: NominatimAddressDto? = null,
)

@Serializable
data class NominatimAddressDto(
    val road: String? = null,
    val pedestrian: String? = null,
    @SerialName("house_number") val houseNumber: String? = null,
    val amenity: String? = null,
    val shop: String? = null,
    val city: String? = null,
    val town: String? = null,
    val village: String? = null,
    val state: String? = null,
    val country: String? = null,
)

/**
 * Free zero-API-key routing, dual Russian geocoding (Nominatim + Photon), and reverse geocoding client.
 */
class RoutingClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    suspend fun fetchDrivingRoute(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destinationName: String,
    ): Result<NavigationRoute> = withContext(Dispatchers.IO) {
        runCatching {
            val fLon = String.format(Locale.US, "%.6f", fromLon)
            val fLat = String.format(Locale.US, "%.6f", fromLat)
            val tLon = String.format(Locale.US, "%.6f", toLon)
            val tLat = String.format(Locale.US, "%.6f", toLat)
            val url = "https://router.project-osrm.org/route/v1/driving/$fLon,$fLat;$tLon,$tLat" +
                "?overview=full&geometries=geojson&steps=true"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Ошибка маршрута: HTTP ${response.code}")
                val body = response.body?.string() ?: error("Пустой ответ маршрутизатора")
                val parsed = json.decodeFromString<OsrmRouteResponse>(body)
                val dto = parsed.routes.firstOrNull() ?: error("Маршрут не найден")
                val geometry = dto.geometry?.coordinates
                    ?.filter { it.size >= 2 }
                    ?.map { RoutePoint(lat = it[1], lon = it[0]) }
                    .orEmpty()
                if (geometry.size < 2) error("Недостаточно точек маршрута")

                val steps = dto.legs.firstOrNull()?.steps?.mapNotNull { step ->
                    val m = step.maneuver ?: return@mapNotNull null
                    if (m.location.size < 2) return@mapNotNull null
                    val (type, labelRu) = mapManeuver(m.type, m.modifier)
                    RouteStep(
                        instructionRu = labelRu,
                        roadName = step.name.trim(),
                        maneuver = type,
                        distanceMeters = step.distance,
                        targetLat = m.location[1],
                        targetLon = m.location[0],
                    )
                }.orEmpty()

                NavigationRoute(
                    destinationName = destinationName,
                    destLat = toLat,
                    destLon = toLon,
                    geometry = geometry,
                    steps = steps,
                    totalDistanceMeters = dto.distance,
                    totalDurationSeconds = dto.duration,
                )
            }
        }
    }

    suspend fun reverseGeocode(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://nominatim.openstreetmap.org/reverse".toHttpUrl().newBuilder()
                .addQueryParameter("lat", String.format(Locale.US, "%.6f", lat))
                .addQueryParameter("lon", String.format(Locale.US, "%.6f", lon))
                .addQueryParameter("format", "json")
                .addQueryParameter("addressdetails", "1")
                .addQueryParameter("accept-language", "ru")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val dto = json.decodeFromString<NominatimPlaceDto>(body)
                formatShortAddress(dto.address, dto.name, dto.displayName)
            }
        }.getOrNull()
    }

    suspend fun searchPlaces(
        query: String,
        biasLat: Double,
        biasLon: Double,
        boundedOnly: Boolean = false,
    ): Result<List<PlaceSearchResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        runCatching {
            val nominatimResults = queryNominatim(trimmed, biasLat, biasLon, boundedOnly)
            val photonResults = if (!boundedOnly || nominatimResults.size < 4) {
                queryPhoton(trimmed, biasLat, biasLon)
            } else {
                emptyList()
            }

            // Merge & deduplicate within 80 m
            val merged = ArrayList<PlaceSearchResult>(nominatimResults.size + photonResults.size)
            for (candidate in nominatimResults + photonResults) {
                val duplicate = merged.any {
                    GeoMath.distanceMeters(it.lat, it.lon, candidate.lat, candidate.lon) < 80.0
                }
                if (!duplicate) {
                    merged.add(candidate)
                }
            }

            val finalResults = if (boundedOnly) {
                merged.sortedBy { GeoMath.distanceMeters(biasLat, biasLon, it.lat, it.lon) }
            } else {
                merged
            }
            finalResults.take(10)
        }
    }

    private fun queryNominatim(
        query: String,
        biasLat: Double,
        biasLon: Double,
        boundedOnly: Boolean,
    ): List<PlaceSearchResult> = runCatching {
        val delta = 0.25
        val viewbox = String.format(
            Locale.US,
            "%.4f,%.4f,%.4f,%.4f",
            biasLon - delta,
            biasLat + delta,
            biasLon + delta,
            biasLat - delta,
        )
        val url = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "json")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("limit", "8")
            .addQueryParameter("accept-language", "ru")
            .addQueryParameter("viewbox", viewbox)
            .addQueryParameter("bounded", if (boundedOnly) "1" else "0")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val body = response.body?.string() ?: return@use emptyList()
            val list = json.decodeFromString<List<NominatimPlaceDto>>(body)
            list.mapNotNull { dto ->
                val lat = dto.lat?.toDoubleOrNull() ?: return@mapNotNull null
                val lon = dto.lon?.toDoubleOrNull() ?: return@mapNotNull null
                val shortName = formatShortAddress(dto.address, dto.name, dto.displayName)
                    ?: return@mapNotNull null
                val city = dto.address?.city ?: dto.address?.town ?: dto.address?.village
                val subtitle = listOfNotNull(
                    dto.address?.road?.takeIf { !shortName.contains(it, ignoreCase = true) },
                    city?.takeIf { !shortName.contains(it, ignoreCase = true) },
                    dto.address?.state?.takeIf { it != city },
                ).filter { it.isNotBlank() }.distinct().joinToString(", ")

                PlaceSearchResult(
                    name = shortName,
                    subtitle = subtitle,
                    lat = lat,
                    lon = lon,
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun queryPhoton(
        query: String,
        biasLat: Double,
        biasLon: Double,
    ): List<PlaceSearchResult> = runCatching {
        val url = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "8")
            .addQueryParameter("lat", String.format(Locale.US, "%.5f", biasLat))
            .addQueryParameter("lon", String.format(Locale.US, "%.5f", biasLon))
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use emptyList()
            val body = response.body?.string() ?: return@use emptyList()
            val dto = json.decodeFromString<PhotonResponse>(body)
            dto.features.mapNotNull { f ->
                val coords = f.geometry?.coordinates ?: return@mapNotNull null
                if (coords.size < 2) return@mapNotNull null
                val props = f.properties ?: return@mapNotNull null
                val primaryName = props.name?.takeIf { it.isNotBlank() }
                    ?: listOfNotNull(props.street, props.houseNumber).joinToString(", ").takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val subtitle = listOfNotNull(
                    props.street?.takeIf { it != primaryName },
                    props.houseNumber?.takeIf { !primaryName.contains(it) },
                    props.city,
                    props.state?.takeIf { it != props.city },
                ).filter { it.isNotBlank() }.distinct().joinToString(", ")

                PlaceSearchResult(
                    name = primaryName,
                    subtitle = subtitle.ifBlank { props.country.orEmpty() },
                    lat = coords[1],
                    lon = coords[0],
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun formatShortAddress(
        addr: NominatimAddressDto?,
        name: String?,
        displayName: String?,
    ): String? {
        val road = addr?.road ?: addr?.pedestrian
        val house = addr?.houseNumber
        val poi = name?.takeIf { it.isNotBlank() } ?: addr?.amenity ?: addr?.shop

        val formatted = when {
            !poi.isNullOrBlank() && !road.isNullOrBlank() && !poi.equals(road, ignoreCase = true) -> {
                if (!house.isNullOrBlank()) "$poi, $road, $house" else "$poi, $road"
            }
            !road.isNullOrBlank() && !house.isNullOrBlank() -> "$road, $house"
            !road.isNullOrBlank() -> road
            !poi.isNullOrBlank() -> poi
            else -> displayName?.split(',')?.take(2)?.joinToString(", ")?.trim()
        }
        return formatted?.takeIf { it.isNotBlank() }
    }

    private fun mapManeuver(type: String, modifier: String?): Pair<ManeuverType, String> {
        val t = type.lowercase(Locale.ROOT)
        val m = modifier.orEmpty().lowercase(Locale.ROOT)
        return when (t) {
            "depart" -> ManeuverType.DEPART to "Начало маршрута"
            "arrive" -> ManeuverType.ARRIVE to "Прибытие"
            "roundabout", "rotary", "roundabout turn" -> ManeuverType.ROUNDABOUT to "Круговое движение"
            else -> when (m) {
                "uturn" -> ManeuverType.UTURN to "Разворот"
                "sharp left" -> ManeuverType.SHARP_LEFT to "Резко налево"
                "left" -> ManeuverType.TURN_LEFT to "Налево"
                "slight left" -> ManeuverType.SLIGHT_LEFT to "Держитесь левее"
                "sharp right" -> ManeuverType.SHARP_RIGHT to "Резко направо"
                "right" -> ManeuverType.TURN_RIGHT to "Направо"
                "slight right" -> ManeuverType.SLIGHT_RIGHT to "Держитесь правее"
                else -> ManeuverType.STRAIGHT to "Прямо"
            }
        }
    }

    companion object {
        private const val USER_AGENT = "CarLauncherRK3326/1.3 (Android; car-launcher)"
    }
}
