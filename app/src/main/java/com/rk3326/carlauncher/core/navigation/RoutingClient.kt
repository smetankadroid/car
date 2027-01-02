package com.rk3326.carlauncher.core.navigation

import com.rk3326.carlauncher.core.speedcam.GeoMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt

// --- Valhalla DTOs ---

@Serializable
data class ValhallaRouteRequest(
    val locations: List<ValhallaLocationDto>,
    val costing: String = "auto",
    val alternates: Int = 2,
    @SerialName("directions_options") val directionsOptions: ValhallaDirectionsOptionsDto = ValhallaDirectionsOptionsDto(),
)

@Serializable
data class ValhallaLocationDto(
    val lat: Double,
    val lon: Double,
    val heading: Double? = null,
    @SerialName("heading_tolerance") val headingTolerance: Int? = null,
)

@Serializable
data class ValhallaDirectionsOptionsDto(
    val language: String = "ru-RU",
    val units: String = "km",
)

@Serializable
data class ValhallaRouteResponse(
    val trip: ValhallaTripDto? = null,
    val alternates: List<ValhallaAlternateDto> = emptyList(),
)

@Serializable
data class ValhallaAlternateDto(
    val trip: ValhallaTripDto? = null,
)

@Serializable
data class ValhallaTripDto(
    val summary: ValhallaSummaryDto? = null,
    val legs: List<ValhallaLegDto> = emptyList(),
)

@Serializable
data class ValhallaSummaryDto(
    val length: Double = 0.0,
    val time: Double = 0.0,
)

@Serializable
data class ValhallaLegDto(
    val shape: String = "",
    val maneuvers: List<ValhallaManeuverDto> = emptyList(),
)

@Serializable
data class ValhallaManeuverDto(
    val type: Int = 0,
    val instruction: String? = null,
    @SerialName("verbal_pre_transition_instruction") val verbalPreTransitionInstruction: String? = null,
    @SerialName("street_names") val streetNames: List<String> = emptyList(),
    val length: Double = 0.0,
    @SerialName("begin_shape_index") val beginShapeIndex: Int = 0,
    @SerialName("roundabout_exit_count") val roundaboutExitCount: Int? = null,
)

// --- OSRM DTOs ---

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

// --- Geocoding DTOs (Nominatim + Photon) ---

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

internal data class PoiCategorySpec(
    val nominatimKeywords: List<String>,
    val photonOsmTags: List<String>,
    val fallbackLabelRu: String,
)

internal fun matchRussianPoiCategory(query: String): PoiCategorySpec? {
    val fillerWords = setOf("ближайшее", "ближайшая", "ближайший", "ближайшие", "рядом", "поблизости")
    val normalized = query
        .lowercase(Locale("ru", "RU"))
        .replace('ё', 'е')
        .split(Regex("[\\s,]+"))
        .filter { it.isNotBlank() && it !in fillerWords }
        .joinToString(" ")
        .trim()
    if (normalized.isEmpty()) return null

    return POI_CATEGORIES.firstOrNull { (_, keywords) -> normalized in keywords }?.first
}

internal fun rankAndDeduplicatePlaces(
    candidates: List<PlaceSearchResult>,
    biasLat: Double,
    biasLon: Double,
    maxDistanceMeters: Int? = null,
): List<PlaceSearchResult> {
    val deduped = ArrayList<PlaceSearchResult>(candidates.size)
    for (raw in candidates) {
        val dist = GeoMath.distanceMeters(biasLat, biasLon, raw.lat, raw.lon).roundToInt()
        if (maxDistanceMeters != null && dist > maxDistanceMeters) continue
        val candidate = raw.copy(distanceMeters = dist)
        val existingIdx = deduped.indexOfFirst {
            GeoMath.distanceMeters(it.lat, it.lon, candidate.lat, candidate.lon) < 80.0
        }
        if (existingIdx < 0) {
            deduped.add(candidate)
        } else {
            val existing = deduped[existingIdx]
            val existingScore = existing.name.length + existing.subtitle.length
            val candidateScore = candidate.name.length + candidate.subtitle.length
            if (candidateScore > existingScore) {
                deduped[existingIdx] = candidate
            }
        }
    }

    return if (maxDistanceMeters != null) {
        deduped.sortedBy { it.distanceMeters ?: Int.MAX_VALUE }
    } else {
        deduped.sortedWith(
            compareBy<PlaceSearchResult>(
                { if ((it.distanceMeters ?: Int.MAX_VALUE) <= LOCAL_PRIORITY_RADIUS_METERS) 0 else 1 },
                { it.distanceMeters ?: Int.MAX_VALUE },
            ),
        )
    }
}

private const val LOCAL_PRIORITY_RADIUS_METERS = 50_000
private const val MAX_LOCAL_POI_RADIUS_METERS = 80_000

private val POI_CATEGORIES: List<Pair<PoiCategorySpec, Set<String>>> = listOf(
    PoiCategorySpec(
        nominatimKeywords = listOf("cafe", "restaurant"),
        photonOsmTags = listOf("amenity:cafe", "amenity:restaurant", "amenity:fast_food"),
        fallbackLabelRu = "Кафе",
    ) to setOf("кафе", "кофе", "кофейня", "поесть", "еда"),
    PoiCategorySpec(
        nominatimKeywords = listOf("restaurant"),
        photonOsmTags = listOf("amenity:restaurant"),
        fallbackLabelRu = "Ресторан",
    ) to setOf("ресторан"),
    PoiCategorySpec(
        nominatimKeywords = listOf("fast_food"),
        photonOsmTags = listOf("amenity:fast_food"),
        fallbackLabelRu = "Фастфуд",
    ) to setOf("фастфуд", "бургер", "шаурма"),
    PoiCategorySpec(
        nominatimKeywords = listOf("fuel"),
        photonOsmTags = listOf("amenity:fuel"),
        fallbackLabelRu = "АЗС",
    ) to setOf("азс", "заправка", "бензин", "топливо"),
    PoiCategorySpec(
        nominatimKeywords = listOf("car_wash"),
        photonOsmTags = listOf("amenity:car_wash"),
        fallbackLabelRu = "Автомойка",
    ) to setOf("мойка", "автомойка"),
    PoiCategorySpec(
        nominatimKeywords = listOf("parking"),
        photonOsmTags = listOf("amenity:parking"),
        fallbackLabelRu = "Парковка",
    ) to setOf("парковка", "стоянка"),
    PoiCategorySpec(
        nominatimKeywords = listOf("supermarket", "convenience"),
        photonOsmTags = listOf("shop:supermarket", "shop:convenience"),
        fallbackLabelRu = "Магазин",
    ) to setOf("магазин", "продукты", "супермаркет"),
    PoiCategorySpec(
        nominatimKeywords = listOf("pharmacy"),
        photonOsmTags = listOf("amenity:pharmacy"),
        fallbackLabelRu = "Аптека",
    ) to setOf("аптека"),
    PoiCategorySpec(
        nominatimKeywords = listOf("car_repair"),
        photonOsmTags = listOf("shop:car_repair"),
        fallbackLabelRu = "Автосервис",
    ) to setOf("шиномонтаж", "автосервис", "сто", "сервис"),
    PoiCategorySpec(
        nominatimKeywords = listOf("atm", "bank"),
        photonOsmTags = listOf("amenity:atm", "amenity:bank"),
        fallbackLabelRu = "Банкомат",
    ) to setOf("банкомат", "банк"),
    PoiCategorySpec(
        nominatimKeywords = listOf("hospital", "clinic"),
        photonOsmTags = listOf("amenity:hospital", "amenity:clinic"),
        fallbackLabelRu = "Клиника",
    ) to setOf("больница", "клиника", "поликлиника"),
    PoiCategorySpec(
        nominatimKeywords = listOf("hotel"),
        photonOsmTags = listOf("tourism:hotel"),
        fallbackLabelRu = "Гостиница",
    ) to setOf("отель", "гостиница"),
)

/**
 * Unified routing & geocoding client:
 * - When a TomTom API key is set: uses TomTom Routing (traffic + alternatives), Fuzzy Search,
 *   and Reverse Geocode first, transparently falling back to free open providers on error.
 * - Without a key: uses Valhalla (primary with alternates) + OSRM fallback + local-first
 *   Nominatim/Photon search (zero VK, zero hardcoded secrets).
 */
class RoutingClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    },
) {
    private val tomTomClient = TomTomClient(httpClient, json)

    @Volatile
    private var tomTomApiKey: String = ""

    @Volatile
    private var snapToRoadsForbidden: Boolean = false

    fun setTomTomApiKey(key: String) {
        val trimmed = key.trim()
        if (trimmed != tomTomApiKey) {
            snapToRoadsForbidden = false
        }
        tomTomApiKey = trimmed
    }

    suspend fun validateTomTomKey(key: String): Result<Unit> = tomTomClient.validateApiKey(key)

    suspend fun fetchRoadSpeedLimit(
        prevLat: Double,
        prevLon: Double,
        prevHeadingDeg: Float,
        currLat: Double,
        currLon: Double,
        currHeadingDeg: Float,
    ): Int? {
        val key = tomTomApiKey
        if (key.isBlank() || snapToRoadsForbidden) return null
        return when (
            val result = tomTomClient.fetchRoadSpeedLimit(
                apiKey = key,
                prevLat = prevLat,
                prevLon = prevLon,
                prevHeadingDeg = prevHeadingDeg,
                currLat = currLat,
                currLon = currLon,
                currHeadingDeg = currHeadingDeg,
            )
        ) {
            is RoadSpeedLimitResult.Available -> result.speedLimitKmh
            RoadSpeedLimitResult.Forbidden -> {
                snapToRoadsForbidden = true
                null
            }
            RoadSpeedLimitResult.Failed -> null
        }
    }

    suspend fun fetchDrivingRoute(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destinationName: String,
    ): Result<NavigationRoute> = fetchDrivingRoutes(
        fromLat = fromLat,
        fromLon = fromLon,
        toLat = toLat,
        toLon = toLon,
        destinationName = destinationName,
        headingDeg = null,
    ).map { it.first() }

    suspend fun fetchDrivingRoutes(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destinationName: String,
        headingDeg: Float? = null,
        waypoints: List<RouteWaypoint> = emptyList(),
    ): Result<List<NavigationRoute>> = withContext(Dispatchers.IO) {
        val ttKey = tomTomApiKey
        if (ttKey.isNotBlank()) {
            val ttRoutes = tomTomClient.fetchDrivingRoutes(
                apiKey = ttKey,
                fromLat = fromLat,
                fromLon = fromLon,
                toLat = toLat,
                toLon = toLon,
                destinationName = destinationName,
                headingDeg = headingDeg,
                waypoints = waypoints,
            ).getOrNull()
            if (!ttRoutes.isNullOrEmpty()) {
                return@withContext Result.success(ttRoutes)
            }
        }

        val valhallaRoutes = runCatching {
            queryValhallaRoutes(fromLat, fromLon, toLat, toLon, destinationName, headingDeg, waypoints)
        }.getOrNull()

        if (!valhallaRoutes.isNullOrEmpty()) {
            return@withContext Result.success(valhallaRoutes)
        }

        runCatching {
            queryOsrmRoutes(fromLat, fromLon, toLat, toLon, destinationName, waypoints)
        }
    }

    suspend fun fetchRouteSummary(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
    ): RouteSummaryEta? = withContext(Dispatchers.IO) {
        val ttKey = tomTomApiKey
        if (ttKey.isNotBlank()) {
            val tt = tomTomClient.fetchRouteSummary(ttKey, fromLat, fromLon, toLat, toLon)
            if (tt != null) return@withContext tt
        }
        runCatching {
            val fLon = String.format(Locale.US, "%.6f", fromLon)
            val fLat = String.format(Locale.US, "%.6f", fromLat)
            val tLon = String.format(Locale.US, "%.6f", toLon)
            val tLat = String.format(Locale.US, "%.6f", toLat)
            val url = "https://router.project-osrm.org/route/v1/driving/$fLon,$fLat;$tLon,$tLat?overview=false&steps=false"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val route = json.decodeFromString<OsrmRouteResponse>(body).routes.firstOrNull() ?: return@use null
                RouteSummaryEta(
                    durationSeconds = route.duration.roundToInt().coerceAtLeast(0),
                    distanceMeters = route.distance.roundToInt().coerceAtLeast(0),
                    trafficDelaySeconds = 0,
                )
            }
        }.getOrNull()
    }

    private fun queryValhallaRoutes(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destinationName: String,
        headingDeg: Float?,
        waypoints: List<RouteWaypoint>,
    ): List<NavigationRoute> {
        val origin = if (headingDeg != null) {
            ValhallaLocationDto(
                lat = fromLat,
                lon = fromLon,
                heading = headingDeg.toDouble(),
                headingTolerance = 45,
            )
        } else {
            ValhallaLocationDto(lat = fromLat, lon = fromLon)
        }
        val locations = buildList {
            add(origin)
            waypoints.forEach { add(ValhallaLocationDto(lat = it.lat, lon = it.lon)) }
            add(ValhallaLocationDto(lat = toLat, lon = toLon))
        }
        val payload = ValhallaRouteRequest(
            locations = locations,
            costing = "auto",
            alternates = if (waypoints.isEmpty()) 2 else 0,
            directionsOptions = ValhallaDirectionsOptionsDto(language = "ru-RU", units = "km"),
        )
        val bodyJson = json.encodeToString(payload)
        val request = Request.Builder()
            .url(VALHALLA_URL)
            .header("User-Agent", USER_AGENT)
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Valhalla HTTP ${response.code}")
            val body = response.body?.string() ?: error("Пустой ответ Valhalla")
            val parsed = json.decodeFromString<ValhallaRouteResponse>(body)
            val allTrips = buildList {
                parsed.trip?.let { add(it) }
                parsed.alternates.forEach { alt -> alt.trip?.let { add(it) } }
            }
            val mapped = allTrips.mapNotNull { trip ->
                parseValhallaTrip(trip, toLat, toLon, destinationName, waypoints)
            }
            if (mapped.isEmpty()) error("Маршрут Valhalla не найден")
            return dedupAndSortRoutes(mapped)
        }
    }

    private fun parseValhallaTrip(
        trip: ValhallaTripDto,
        toLat: Double,
        toLon: Double,
        destinationName: String,
        waypoints: List<RouteWaypoint>,
    ): NavigationRoute? {
        if (trip.legs.isEmpty()) return null
        val geometry = ArrayList<RoutePoint>()
        val steps = ArrayList<RouteStep>()
        val waypointVertexIndices = ArrayList<Int>()

        trip.legs.forEachIndexed { legIdx, leg ->
            val legGeom = PolylineDecoder.decode(leg.shape, precision = 1e6)
            if (legGeom.isEmpty()) return@forEachIndexed
            val vertexOffset = geometry.size
            geometry.addAll(legGeom)
            if (legIdx < trip.legs.lastIndex) {
                waypointVertexIndices.add((geometry.size - 1).coerceAtLeast(0))
            }
            val isLastLeg = legIdx == trip.legs.lastIndex
            leg.maneuvers.forEach { m ->
                val rawPair = mapValhallaManeuver(m.type, m.roundaboutExitCount)
                val (type, baseLabel) = if (!isLastLeg && m.type in 4..6) {
                    ManeuverType.WAYPOINT to "Промежуточная точка"
                } else {
                    rawPair
                }
                val safeIdx = (vertexOffset + m.beginShapeIndex).coerceIn(0, geometry.lastIndex)
                val pt = geometry[safeIdx]
                val verbal = m.verbalPreTransitionInstruction?.trim().takeUnless { it.isNullOrEmpty() }
                    ?: m.instruction?.trim().orEmpty()
                steps.add(
                    RouteStep(
                        instructionRu = baseLabel,
                        roadName = m.streetNames.firstOrNull()?.trim().orEmpty(),
                        maneuver = type,
                        distanceMeters = m.length * 1000.0,
                        targetLat = pt.lat,
                        targetLon = pt.lon,
                        shapeIndex = safeIdx,
                        verbalInstructionRu = verbal,
                        roundaboutExit = m.roundaboutExitCount,
                    ),
                )
            }
        }
        if (geometry.size < 2) return null

        val summary = trip.summary ?: return null
        val safeWpIndices = if (waypointVertexIndices.size == waypoints.size) {
            waypointVertexIndices
        } else {
            waypoints.map { wp -> findNearestVertexIndex(geometry, wp.lat, wp.lon) }
        }
        return NavigationRoute(
            destinationName = destinationName,
            destLat = toLat,
            destLon = toLon,
            geometry = geometry,
            steps = steps,
            totalDistanceMeters = summary.length * 1000.0,
            totalDurationSeconds = summary.time,
            waypoints = waypoints,
            waypointVertexIndices = safeWpIndices,
        )
    }

    private fun queryOsrmRoutes(
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destinationName: String,
        waypoints: List<RouteWaypoint>,
    ): List<NavigationRoute> {
        val stops = buildList {
            add(fromLat to fromLon)
            waypoints.forEach { add(it.lat to it.lon) }
            add(toLat to toLon)
        }
        val coordsPath = stops.joinToString(";") { (lat, lon) ->
            String.format(Locale.US, "%.6f,%.6f", lon, lat)
        }
        val altsParam = if (waypoints.isEmpty()) "true" else "false"
        val url = "https://router.project-osrm.org/route/v1/driving/$coordsPath" +
            "?overview=full&geometries=geojson&steps=true&alternatives=$altsParam"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Ошибка маршрута: HTTP ${response.code}")
            val body = response.body?.string() ?: error("Пустой ответ маршрутизатора")
            val parsed = json.decodeFromString<OsrmRouteResponse>(body)
            val routes = parsed.routes.mapNotNull { dto ->
                val geometry = dto.geometry?.coordinates
                    ?.filter { it.size >= 2 }
                    ?.map { RoutePoint(lat = it[1], lon = it[0]) }
                    .orEmpty()
                if (geometry.size < 2) return@mapNotNull null

                val steps = dto.legs.flatMapIndexed { legIdx, leg ->
                    val isLastLeg = legIdx == dto.legs.lastIndex
                    leg.steps.mapNotNull { step ->
                        val m = step.maneuver ?: return@mapNotNull null
                        if (m.location.size < 2) return@mapNotNull null
                        val rawPair = mapOsrmManeuver(m.type, m.modifier)
                        val (type, labelRu) = if (!isLastLeg && m.type.equals("arrive", ignoreCase = true)) {
                            ManeuverType.WAYPOINT to "Промежуточная точка"
                        } else {
                            rawPair
                        }
                        val sLat = m.location[1]
                        val sLon = m.location[0]
                        val nearestIdx = findNearestVertexIndex(geometry, sLat, sLon)
                        RouteStep(
                            instructionRu = labelRu,
                            roadName = step.name.trim(),
                            maneuver = type,
                            distanceMeters = step.distance,
                            targetLat = sLat,
                            targetLon = sLon,
                            shapeIndex = nearestIdx,
                        )
                    }
                }

                val wpIndices = waypoints.map { wp -> findNearestVertexIndex(geometry, wp.lat, wp.lon) }

                NavigationRoute(
                    destinationName = destinationName,
                    destLat = toLat,
                    destLon = toLon,
                    geometry = geometry,
                    steps = steps,
                    totalDistanceMeters = dto.distance,
                    totalDurationSeconds = dto.duration,
                    waypoints = waypoints,
                    waypointVertexIndices = wpIndices,
                )
            }
            if (routes.isEmpty()) error("Маршрут не найден")
            return dedupAndSortRoutes(routes)
        }
    }

    private fun dedupAndSortRoutes(routes: List<NavigationRoute>): List<NavigationRoute> {
        val unique = ArrayList<NavigationRoute>(routes.size)
        for (route in routes.sortedBy { it.totalDurationSeconds }) {
            val isDuplicate = unique.any { existing ->
                kotlin.math.abs(existing.totalDistanceMeters - route.totalDistanceMeters) < 50.0 &&
                    kotlin.math.abs(existing.totalDurationSeconds - route.totalDurationSeconds) < 15.0
            }
            if (!isDuplicate) unique.add(route)
        }
        return unique.take(3)
    }

    private fun findNearestVertexIndex(geom: List<RoutePoint>, lat: Double, lon: Double): Int {
        var bestIdx = 0
        var bestDist = Double.MAX_VALUE
        for (i in geom.indices) {
            val d = GeoMath.distanceMeters(lat, lon, geom[i].lat, geom[i].lon)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return bestIdx
    }

    suspend fun reverseGeocode(lat: Double, lon: Double): String? =
        reverseGeocodeDetailed(lat, lon)?.fullAddress

    suspend fun reverseGeocodeDetailed(lat: Double, lon: Double): ReverseGeocodeResult? = withContext(Dispatchers.IO) {
        val ttKey = tomTomApiKey
        if (ttKey.isNotBlank()) {
            val ttRes = tomTomClient.reverseGeocodeDetailed(ttKey, lat, lon)
            if (ttRes != null) return@withContext ttRes
        }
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
                val full = formatShortAddress(dto.address, dto.name, dto.displayName) ?: return@use null
                val street = (dto.address?.road ?: dto.address?.pedestrian)?.trim()?.takeIf { it.isNotEmpty() }
                val city = (dto.address?.city ?: dto.address?.town ?: dto.address?.village)?.trim()?.takeIf { it.isNotEmpty() }
                ReverseGeocodeResult(
                    streetName = street,
                    fullAddress = full,
                    city = city,
                )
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

        val category = matchRussianPoiCategory(trimmed)
        val ttKey = tomTomApiKey
        if (ttKey.isNotBlank()) {
            val ttResults = runCatching {
                if (category != null || boundedOnly) {
                    val primary = tomTomClient.searchPlaces(ttKey, trimmed, biasLat, biasLon, radiusMeters = 25_000)
                        .getOrDefault(emptyList())
                    val rankedPrimary = rankAndDeduplicatePlaces(
                        candidates = primary,
                        biasLat = biasLat,
                        biasLon = biasLon,
                        maxDistanceMeters = MAX_LOCAL_POI_RADIUS_METERS,
                    )
                    if (rankedPrimary.size >= 3) {
                        rankedPrimary.take(12)
                    } else {
                        val wider = tomTomClient.searchPlaces(ttKey, trimmed, biasLat, biasLon, radiusMeters = 60_000)
                            .getOrDefault(emptyList())
                        rankAndDeduplicatePlaces(
                            candidates = primary + wider,
                            biasLat = biasLat,
                            biasLon = biasLon,
                            maxDistanceMeters = MAX_LOCAL_POI_RADIUS_METERS,
                        ).take(12)
                    }
                } else {
                    val local = tomTomClient.searchPlaces(ttKey, trimmed, biasLat, biasLon, radiusMeters = 35_000)
                        .getOrDefault(emptyList())
                    val localRanked = rankAndDeduplicatePlaces(
                        candidates = local,
                        biasLat = biasLat,
                        biasLon = biasLon,
                        maxDistanceMeters = LOCAL_PRIORITY_RADIUS_METERS,
                    )
                    if (localRanked.size >= 3) {
                        localRanked.take(12)
                    } else {
                        val global = tomTomClient.searchPlaces(ttKey, trimmed, biasLat, biasLon, radiusMeters = null)
                            .getOrDefault(emptyList())
                        rankAndDeduplicatePlaces(
                            candidates = localRanked + global,
                            biasLat = biasLat,
                            biasLon = biasLon,
                            maxDistanceMeters = null,
                        ).take(12)
                    }
                }
            }.getOrNull()

            if (!ttResults.isNullOrEmpty()) {
                return@withContext Result.success(ttResults)
            }
        }

        runCatching {
            if (category != null || boundedOnly) {
                // Strict local POI mode: never return results 3,000 km away
                val primary = queryLocalCategoryOrBounded(
                    query = trimmed,
                    category = category,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    radiusKm = 20.0,
                )
                val rankedPrimary = rankAndDeduplicatePlaces(
                    candidates = primary,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    maxDistanceMeters = MAX_LOCAL_POI_RADIUS_METERS,
                )
                if (rankedPrimary.size >= 3) {
                    return@runCatching rankedPrimary.take(12)
                }
                val expanded = queryLocalCategoryOrBounded(
                    query = trimmed,
                    category = category,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    radiusKm = 60.0,
                )
                rankAndDeduplicatePlaces(
                    candidates = primary + expanded,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    maxDistanceMeters = MAX_LOCAL_POI_RADIUS_METERS,
                ).take(12)
            } else {
                // Free-text address or brand: local-first pass (±30 km), then global fallback only if < 3 hits
                val (localBoxW, localBoxH) = bboxDeltas(biasLat, 30.0)
                val localNom = queryNominatim(
                    query = trimmed,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    deltaLat = localBoxH,
                    deltaLon = localBoxW,
                    bounded = true,
                    limit = 10,
                )
                val localPhoton = queryPhoton(
                    query = trimmed,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    deltaLat = localBoxH,
                    deltaLon = localBoxW,
                    includeBbox = true,
                    limit = 10,
                )
                val localRanked = rankAndDeduplicatePlaces(
                    candidates = localNom + localPhoton,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    maxDistanceMeters = LOCAL_PRIORITY_RADIUS_METERS,
                )
                if (localRanked.size >= 3) {
                    return@runCatching localRanked.take(12)
                }

                val globalNom = queryNominatim(
                    query = trimmed,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    deltaLat = localBoxH,
                    deltaLon = localBoxW,
                    bounded = false,
                    limit = 8,
                )
                val globalPhoton = queryPhoton(
                    query = trimmed,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    deltaLat = localBoxH,
                    deltaLon = localBoxW,
                    includeBbox = false,
                    limit = 8,
                )
                rankAndDeduplicatePlaces(
                    candidates = localRanked + globalNom + globalPhoton,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    maxDistanceMeters = null,
                ).take(12)
            }
        }
    }

    private fun queryLocalCategoryOrBounded(
        query: String,
        category: PoiCategorySpec?,
        biasLat: Double,
        biasLon: Double,
        radiusKm: Double,
    ): List<PlaceSearchResult> {
        val (dLon, dLat) = bboxDeltas(biasLat, radiusKm)
        val collected = ArrayList<PlaceSearchResult>(24)

        if (category != null) {
            for (kw in category.nominatimKeywords) {
                collected.addAll(
                    queryNominatim(
                        query = kw,
                        biasLat = biasLat,
                        biasLon = biasLon,
                        deltaLat = dLat,
                        deltaLon = dLon,
                        bounded = true,
                        limit = 12,
                        fallbackPrefix = category.fallbackLabelRu,
                    ),
                )
            }
            collected.addAll(
                queryPhoton(
                    query = query,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    deltaLat = dLat,
                    deltaLon = dLon,
                    includeBbox = true,
                    osmTags = category.photonOsmTags,
                    limit = 12,
                    fallbackPrefix = category.fallbackLabelRu,
                ),
            )
        } else {
            collected.addAll(
                queryNominatim(
                    query = query,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    deltaLat = dLat,
                    deltaLon = dLon,
                    bounded = true,
                    limit = 12,
                ),
            )
            collected.addAll(
                queryPhoton(
                    query = query,
                    biasLat = biasLat,
                    biasLon = biasLon,
                    deltaLat = dLat,
                    deltaLon = dLon,
                    includeBbox = true,
                    limit = 12,
                ),
            )
        }
        return collected
    }

    private fun bboxDeltas(latDeg: Double, radiusKm: Double): Pair<Double, Double> {
        val dLat = radiusKm / 111.32
        val cosLat = cos(Math.toRadians(latDeg)).coerceAtLeast(0.25)
        val dLon = dLat / cosLat
        return dLon to dLat
    }

    private fun queryNominatim(
        query: String,
        biasLat: Double,
        biasLon: Double,
        deltaLat: Double,
        deltaLon: Double,
        bounded: Boolean,
        limit: Int,
        fallbackPrefix: String? = null,
    ): List<PlaceSearchResult> = runCatching {
        val viewbox = String.format(
            Locale.US,
            "%.4f,%.4f,%.4f,%.4f",
            biasLon - deltaLon,
            biasLat + deltaLat,
            biasLon + deltaLon,
            biasLat - deltaLat,
        )
        val url = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("format", "json")
            .addQueryParameter("addressdetails", "1")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("accept-language", "ru")
            .addQueryParameter("viewbox", viewbox)
            .addQueryParameter("bounded", if (bounded) "1" else "0")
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
                val shortName = formatShortAddress(dto.address, dto.name, dto.displayName, fallbackPrefix)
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
        deltaLat: Double,
        deltaLon: Double,
        includeBbox: Boolean,
        osmTags: List<String> = emptyList(),
        limit: Int = 10,
        fallbackPrefix: String? = null,
    ): List<PlaceSearchResult> = runCatching {
        val builder = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("lat", String.format(Locale.US, "%.5f", biasLat))
            .addQueryParameter("lon", String.format(Locale.US, "%.5f", biasLon))
        if (includeBbox) {
            val bbox = String.format(
                Locale.US,
                "%.4f,%.4f,%.4f,%.4f",
                biasLon - deltaLon,
                biasLat - deltaLat,
                biasLon + deltaLon,
                biasLat + deltaLat,
            )
            builder.addQueryParameter("bbox", bbox)
        }
        for (tag in osmTags) {
            builder.addQueryParameter("osm_tag", tag)
        }

        val request = Request.Builder()
            .url(builder.build())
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
                val rawName = props.name?.takeIf { it.isNotBlank() }
                val streetPart = listOfNotNull(props.street, props.houseNumber).joinToString(", ")
                    .takeIf { it.isNotBlank() }
                val primaryName = when {
                    rawName != null -> rawName
                    fallbackPrefix != null && streetPart != null -> "$fallbackPrefix — $streetPart"
                    fallbackPrefix != null -> fallbackPrefix
                    streetPart != null -> streetPart
                    else -> return@mapNotNull null
                }
                val subtitle = listOfNotNull(
                    props.street?.takeIf { !primaryName.contains(it, ignoreCase = true) },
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
        fallbackPrefix: String? = null,
    ): String? {
        val road = addr?.road ?: addr?.pedestrian
        val house = addr?.houseNumber
        val poi = name?.takeIf { it.isNotBlank() } ?: addr?.amenity ?: addr?.shop

        val formatted = when {
            !poi.isNullOrBlank() && !road.isNullOrBlank() && !poi.equals(road, ignoreCase = true) -> {
                if (!house.isNullOrBlank()) "$poi, $road, $house" else "$poi, $road"
            }
            !poi.isNullOrBlank() -> poi
            fallbackPrefix != null && !road.isNullOrBlank() -> {
                if (!house.isNullOrBlank()) "$fallbackPrefix — $road, $house" else "$fallbackPrefix — $road"
            }
            fallbackPrefix != null -> fallbackPrefix
            !road.isNullOrBlank() && !house.isNullOrBlank() -> "$road, $house"
            !road.isNullOrBlank() -> road
            else -> displayName?.split(',')?.take(2)?.joinToString(", ")?.trim()
        }
        return formatted?.takeIf { it.isNotBlank() }
    }

    private fun mapValhallaManeuver(type: Int, roundaboutExit: Int?): Pair<ManeuverType, String> = when (type) {
        1, 2, 3 -> ManeuverType.DEPART to "Начало маршрута"
        4, 5, 6 -> ManeuverType.ARRIVE to "Прибытие"
        7, 8, 22 -> ManeuverType.STRAIGHT to "Прямо"
        9 -> ManeuverType.SLIGHT_RIGHT to "Держитесь правее"
        10 -> ManeuverType.TURN_RIGHT to "Направо"
        11 -> ManeuverType.SHARP_RIGHT to "Резко направо"
        12, 13 -> ManeuverType.UTURN to "Разворот"
        14 -> ManeuverType.SHARP_LEFT to "Резко налево"
        15 -> ManeuverType.TURN_LEFT to "Налево"
        16 -> ManeuverType.SLIGHT_LEFT to "Держитесь левее"
        17, 18, 20, 23 -> ManeuverType.SLIGHT_RIGHT to "Держитесь правее"
        19, 21, 24 -> ManeuverType.SLIGHT_LEFT to "Держитесь левее"
        25 -> ManeuverType.STRAIGHT to "Держитесь прямо"
        26, 27 -> {
            val label = if (roundaboutExit != null && roundaboutExit > 0) {
                "$roundaboutExit-й съезд"
            } else {
                "Круговое движение"
            }
            ManeuverType.ROUNDABOUT to label
        }
        else -> ManeuverType.STRAIGHT to "Прямо"
    }

    private fun mapOsrmManeuver(type: String, modifier: String?): Pair<ManeuverType, String> {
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
        private const val USER_AGENT = "CarLauncherRK3326/1.4 (Android; car-launcher)"
        private const val VALHALLA_URL = "https://valhalla1.openstreetmap.de/route"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
