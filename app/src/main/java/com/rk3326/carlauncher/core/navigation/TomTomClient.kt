package com.rk3326.carlauncher.core.navigation

import com.rk3326.carlauncher.core.speedcam.GeoMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import kotlin.math.roundToInt

// --- TomTom Routing v1 DTOs ---

@Serializable
data class TomTomRouteResponse(
    val routes: List<TomTomRouteDto> = emptyList(),
)

@Serializable
data class TomTomRouteDto(
    val summary: TomTomSummaryDto? = null,
    val legs: List<TomTomLegDto> = emptyList(),
    val guidance: TomTomGuidanceDto? = null,
    val sections: List<TomTomSectionDto> = emptyList(),
)

@Serializable
data class TomTomSectionDto(
    val startPointIndex: Int = 0,
    val endPointIndex: Int = 0,
    val sectionType: String = "",
    val maxSpeedLimitInKmh: Int? = null,
    val lanes: List<TomTomLaneDto> = emptyList(),
)

@Serializable
data class TomTomLaneDto(
    val directions: List<String> = emptyList(),
    val follow: String? = null,
)

// --- TomTom Snap to Roads v1 DTOs ---

@Serializable
data class TomTomSnapResponse(
    val route: List<TomTomSnapElementDto> = emptyList(),
)

@Serializable
data class TomTomSnapElementDto(
    val properties: TomTomSnapPropertiesDto? = null,
)

@Serializable
data class TomTomSnapPropertiesDto(
    val speedLimits: TomTomSpeedLimitDto? = null,
)

@Serializable
data class TomTomSpeedLimitDto(
    val value: Int = 0,
    val unit: String = "kmph",
    val type: String = "",
)

sealed interface RoadSpeedLimitResult {
    data class Available(val speedLimitKmh: Int?) : RoadSpeedLimitResult
    data object Forbidden : RoadSpeedLimitResult
    data object Failed : RoadSpeedLimitResult
}

@Serializable
data class TomTomSummaryDto(
    val lengthInMeters: Double = 0.0,
    val travelTimeInSeconds: Double = 0.0,
    val trafficDelayInSeconds: Int = 0,
)

@Serializable
data class TomTomLegDto(
    val points: List<TomTomPointDto> = emptyList(),
)

@Serializable
data class TomTomPointDto(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
)

@Serializable
data class TomTomGuidanceDto(
    val instructions: List<TomTomInstructionDto> = emptyList(),
)

@Serializable
data class TomTomInstructionDto(
    val routeOffsetInMeters: Int = 0,
    val pointIndex: Int? = null,
    val point: TomTomPointDto? = null,
    val maneuver: String = "",
    val message: String? = null,
    val street: String? = null,
    val roundaboutExitNumber: Int? = null,
)

// --- TomTom Search v2 DTOs ---

@Serializable
data class TomTomSearchResponse(
    val results: List<TomTomSearchResultDto> = emptyList(),
)

@Serializable
data class TomTomSearchResultDto(
    val dist: Double? = null,
    val poi: TomTomPoiDto? = null,
    val address: TomTomAddressDto? = null,
    val position: TomTomLatLonDto? = null,
)

@Serializable
data class TomTomPoiDto(
    val name: String? = null,
)

@Serializable
data class TomTomAddressDto(
    val streetName: String? = null,
    val streetNumber: String? = null,
    val streetNameAndNumber: String? = null,
    val municipality: String? = null,
    val countrySubdivision: String? = null,
    val freeformAddress: String? = null,
)

@Serializable
data class TomTomLatLonDto(
    val lat: Double = 0.0,
    val lon: Double = 0.0,
)

// --- TomTom Reverse Geocode v2 DTOs ---

@Serializable
data class TomTomReverseResponse(
    val addresses: List<TomTomReverseEntryDto> = emptyList(),
)

@Serializable
data class TomTomReverseEntryDto(
    val address: TomTomReverseAddressDto? = null,
)

@Serializable
data class TomTomReverseAddressDto(
    val streetName: String? = null,
    val streetNumber: String? = null,
    val streetNameAndNumber: String? = null,
    val municipality: String? = null,
    val freeformAddress: String? = null,
)

/**
 * TomTom REST API client (Routing v1 with traffic + Fuzzy Search v2 + Reverse Geocode v2).
 * Zero hardcoded keys: caller supplies the user's own free TomTom API key at runtime.
 */
class TomTomClient(
    private val httpClient: OkHttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    },
) {
    suspend fun validateApiKey(apiKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Пустой ключ"))
        runCatching {
            val url = "https://api.tomtom.com/search/2/reverseGeocode/55.7558,37.6173.json".toHttpUrl().newBuilder()
                .addQueryParameter("key", trimmed)
                .addQueryParameter("language", "ru-RU")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    in 200..299 -> Unit
                    401, 403 -> error("Неверный ключ TomTom или превышен лимит")
                    else -> error("Ошибка TomTom: HTTP ${response.code}")
                }
            }
        }
    }

    suspend fun fetchDrivingRoutes(
        apiKey: String,
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
        destinationName: String,
        headingDeg: Float? = null,
        waypoints: List<RouteWaypoint> = emptyList(),
    ): Result<List<NavigationRoute>> = withContext(Dispatchers.IO) {
        runCatching {
            val allStops = buildList {
                add(fromLat to fromLon)
                waypoints.forEach { add(it.lat to it.lon) }
                add(toLat to toLon)
            }
            val locationsPath = allStops.joinToString(":") { (lat, lon) ->
                String.format(Locale.US, "%.6f,%.6f", lat, lon)
            }

            val urlBuilder = "https://api.tomtom.com/routing/1/calculateRoute/$locationsPath/json"
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("key", apiKey.trim())
                .addQueryParameter("traffic", "true")
                // TomTom returns HTTP 400 when maxAlternatives > 0 is combined with waypoints
                .addQueryParameter("maxAlternatives", if (waypoints.isEmpty()) "2" else "0")
                .addQueryParameter("instructionsType", "text")
                .addQueryParameter("language", "ru-RU")
                .addQueryParameter("travelMode", "car")
                .addQueryParameter("routeRepresentation", "polyline")
                .addQueryParameter("computeTravelTimeFor", "all")
                .addQueryParameter("sectionType", "speedLimit")
                .addQueryParameter("sectionType", "lanes")
            if (headingDeg != null) {
                val normalized = ((headingDeg.roundToInt() % 360) + 360) % 360
                urlBuilder.addQueryParameter("vehicleHeading", normalized.toString())
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("TomTom Routing HTTP ${response.code}")
                val body = response.body?.string() ?: error("Пустой ответ TomTom Routing")
                val parsed = parseRoutesJson(body, toLat, toLon, destinationName, waypoints)
                if (parsed.isEmpty()) error("Маршрут TomTom не найден")
                parsed
            }
        }
    }

    suspend fun fetchRouteSummary(
        apiKey: String,
        fromLat: Double,
        fromLon: Double,
        toLat: Double,
        toLon: Double,
    ): RouteSummaryEta? = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return@withContext null
        runCatching {
            val fLat = String.format(Locale.US, "%.6f", fromLat)
            val fLon = String.format(Locale.US, "%.6f", fromLon)
            val tLat = String.format(Locale.US, "%.6f", toLat)
            val tLon = String.format(Locale.US, "%.6f", toLon)
            val url = "https://api.tomtom.com/routing/1/calculateRoute/$fLat,$fLon:$tLat,$tLon/json"
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("key", trimmed)
                .addQueryParameter("traffic", "true")
                .addQueryParameter("routeRepresentation", "none")
                .addQueryParameter("computeTravelTimeFor", "all")
                .addQueryParameter("travelMode", "car")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                val summary = json.decodeFromString<TomTomRouteResponse>(body).routes.firstOrNull()?.summary
                    ?: return@use null
                RouteSummaryEta(
                    durationSeconds = summary.travelTimeInSeconds.roundToInt().coerceAtLeast(0),
                    distanceMeters = summary.lengthInMeters.roundToInt().coerceAtLeast(0),
                    trafficDelaySeconds = summary.trafficDelayInSeconds.coerceAtLeast(0),
                )
            }
        }.getOrNull()
    }

    suspend fun searchPlaces(
        apiKey: String,
        query: String,
        biasLat: Double,
        biasLon: Double,
        radiusMeters: Int? = null,
    ): Result<List<PlaceSearchResult>> = withContext(Dispatchers.IO) {
        val safeQuery = query.trim().replace('/', ' ')
        if (safeQuery.isEmpty()) return@withContext Result.success(emptyList())
        runCatching {
            val urlBuilder = "https://api.tomtom.com/search/2/search".toHttpUrl().newBuilder()
                .addPathSegment("$safeQuery.json")
                .addQueryParameter("key", apiKey.trim())
                .addQueryParameter("lat", String.format(Locale.US, "%.6f", biasLat))
                .addQueryParameter("lon", String.format(Locale.US, "%.6f", biasLon))
                .addQueryParameter("language", "ru-RU")
                .addQueryParameter("limit", "12")
                .addQueryParameter("typeahead", "true")
            if (radiusMeters != null) {
                urlBuilder.addQueryParameter("radius", radiusMeters.toString())
            }

            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("TomTom Search HTTP ${response.code}")
                val body = response.body?.string() ?: return@use emptyList()
                parseSearchJson(body)
            }
        }
    }

    suspend fun reverseGeocode(
        apiKey: String,
        lat: Double,
        lon: Double,
    ): String? = reverseGeocodeDetailed(apiKey, lat, lon)?.fullAddress

    suspend fun reverseGeocodeDetailed(
        apiKey: String,
        lat: Double,
        lon: Double,
    ): ReverseGeocodeResult? = withContext(Dispatchers.IO) {
        runCatching {
            val coords = String.format(Locale.US, "%.6f,%.6f", lat, lon)
            val url = "https://api.tomtom.com/search/2/reverseGeocode/$coords.json".toHttpUrl().newBuilder()
                .addQueryParameter("key", apiKey.trim())
                .addQueryParameter("language", "ru-RU")
                .addQueryParameter("radius", "250")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string() ?: return@use null
                parseReverseGeocodeDetailedJson(body)
            }
        }.getOrNull()
    }

    suspend fun fetchRoadSpeedLimit(
        apiKey: String,
        prevLat: Double,
        prevLon: Double,
        prevHeadingDeg: Float,
        currLat: Double,
        currLon: Double,
        currHeadingDeg: Float,
    ): RoadSpeedLimitResult = withContext(Dispatchers.IO) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return@withContext RoadSpeedLimitResult.Failed
        runCatching {
            val p1 = String.format(Locale.US, "%.6f,%.6f", prevLon, prevLat)
            val p2 = String.format(Locale.US, "%.6f,%.6f", currLon, currLat)
            val h1 = ((prevHeadingDeg.roundToInt() % 360) + 360) % 360
            val h2 = ((currHeadingDeg.roundToInt() % 360) + 360) % 360
            val url = "https://api.tomtom.com/snapToRoads/1".toHttpUrl().newBuilder()
                .addQueryParameter("key", trimmed)
                .addQueryParameter("points", "$p1;$p2")
                .addQueryParameter("headings", "$h1;$h2")
                .addQueryParameter("fields", "{route{properties{id,speedLimits{value,unit,type}}}}")
                .addQueryParameter("vehicleType", "PassengerCar")
                .addQueryParameter("measurementSystem", "metric")
                .addQueryParameter("offroadMargin", "50")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    401, 403 -> RoadSpeedLimitResult.Forbidden
                    in 200..299 -> {
                        val body = response.body?.string().orEmpty()
                        RoadSpeedLimitResult.Available(parseSnapSpeedLimitJson(body))
                    }
                    else -> RoadSpeedLimitResult.Failed
                }
            }
        }.getOrElse { RoadSpeedLimitResult.Failed }
    }

    internal fun parseSnapSpeedLimitJson(body: String): Int? {
        if (body.isBlank()) return null
        val parsed = runCatching { json.decodeFromString<TomTomSnapResponse>(body) }.getOrNull() ?: return null
        val lastLimit = parsed.route
            .mapNotNull { it.properties?.speedLimits }
            .lastOrNull { it.value > 0 } ?: return null
        return if (lastLimit.unit.equals("mph", ignoreCase = true)) {
            ((lastLimit.value * 1.60934) / 5.0).roundToInt() * 5
        } else {
            lastLimit.value
        }
    }

    internal fun parseRoutesJson(
        body: String,
        destLat: Double,
        destLon: Double,
        destinationName: String,
        waypoints: List<RouteWaypoint> = emptyList(),
    ): List<NavigationRoute> {
        val response = json.decodeFromString<TomTomRouteResponse>(body)
        return response.routes.mapNotNull { dto ->
            val summary = dto.summary ?: return@mapNotNull null
            // Concatenate ALL leg points verbatim so TomTom pointIndex / section indices stay aligned
            val geometry = ArrayList<RoutePoint>()
            val waypointVertexIndices = ArrayList<Int>()
            dto.legs.forEachIndexed { legIdx, leg ->
                leg.points.forEach { pt ->
                    geometry.add(RoutePoint(lat = pt.latitude, lon = pt.longitude))
                }
                if (legIdx < dto.legs.lastIndex && geometry.isNotEmpty()) {
                    waypointVertexIndices.add(geometry.lastIndex)
                }
            }
            if (geometry.size < 2) return@mapNotNull null

            val rawInstructions = dto.guidance?.instructions.orEmpty()
            val steps = rawInstructions.mapIndexed { idx, inst ->
                val (type, labelRu) = mapTomTomManeuver(inst.maneuver, inst.roundaboutExitNumber)
                val targetLat = inst.point?.latitude
                val targetLon = inst.point?.longitude
                val safeIdx = when {
                    inst.pointIndex != null && inst.pointIndex in geometry.indices -> inst.pointIndex
                    targetLat != null && targetLon != null -> findNearestVertexIndex(geometry, targetLat, targetLon)
                    else -> 0
                }
                val pt = geometry[safeIdx]
                val nextOffset = rawInstructions.getOrNull(idx + 1)?.routeOffsetInMeters
                    ?: summary.lengthInMeters.roundToInt()
                val segDist = (nextOffset - inst.routeOffsetInMeters).coerceAtLeast(0).toDouble()

                RouteStep(
                    instructionRu = labelRu,
                    roadName = inst.street?.trim().orEmpty(),
                    maneuver = type,
                    distanceMeters = segDist,
                    targetLat = targetLat ?: pt.lat,
                    targetLon = targetLon ?: pt.lon,
                    shapeIndex = safeIdx,
                    verbalInstructionRu = inst.message?.trim().orEmpty(),
                    roundaboutExit = inst.roundaboutExitNumber,
                )
            }

            val speedSections = dto.sections.mapNotNull { sec ->
                val limit = sec.maxSpeedLimitInKmh
                if (sec.sectionType.equals("SPEED_LIMIT", ignoreCase = true) && limit != null && limit > 0) {
                    SpeedLimitSection(
                        startPointIndex = sec.startPointIndex,
                        endPointIndex = sec.endPointIndex,
                        speedLimitKmh = limit,
                    )
                } else {
                    null
                }
            }

            val laneSections = dto.sections.mapNotNull { sec ->
                if (!sec.sectionType.equals("LANES", ignoreCase = true) || sec.lanes.isEmpty()) {
                    return@mapNotNull null
                }
                val parsedLanes = sec.lanes.mapNotNull { laneDto ->
                    val dirs = laneDto.directions.mapNotNull { mapLaneDirection(it) }
                    if (dirs.isEmpty()) return@mapNotNull null
                    LaneGuidanceItem(
                        directions = dirs,
                        followDirection = laneDto.follow?.let { mapLaneDirection(it) },
                    )
                }
                if (parsedLanes.isEmpty()) {
                    null
                } else {
                    LaneSection(
                        startPointIndex = sec.startPointIndex.coerceIn(geometry.indices),
                        endPointIndex = sec.endPointIndex.coerceIn(geometry.indices),
                        lanes = parsedLanes,
                    )
                }
            }

            val safeWpIndices = if (waypointVertexIndices.size == waypoints.size) {
                waypointVertexIndices
            } else {
                waypoints.map { wp -> findNearestVertexIndex(geometry, wp.lat, wp.lon) }
            }

            NavigationRoute(
                destinationName = destinationName,
                destLat = destLat,
                destLon = destLon,
                geometry = geometry,
                steps = steps,
                totalDistanceMeters = summary.lengthInMeters,
                totalDurationSeconds = summary.travelTimeInSeconds,
                trafficDelaySeconds = summary.trafficDelayInSeconds.coerceAtLeast(0),
                speedLimitSections = speedSections,
                laneSections = laneSections,
                waypoints = waypoints,
                waypointVertexIndices = safeWpIndices,
            )
        }.sortedBy { it.totalDurationSeconds }.take(3)
    }

    internal fun parseSearchJson(body: String): List<PlaceSearchResult> {
        val response = json.decodeFromString<TomTomSearchResponse>(body)
        return response.results.mapNotNull { dto ->
            val pos = dto.position ?: return@mapNotNull null
            val addr = dto.address
            val poiName = dto.poi?.name?.trim()?.takeIf { it.isNotEmpty() }
            val streetLine = addr?.streetNameAndNumber?.trim()?.takeIf { it.isNotEmpty() }
                ?: listOfNotNull(addr?.streetName, addr?.streetNumber)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                    .takeIf { it.isNotBlank() }
            val primaryName = poiName ?: streetLine ?: addr?.freeformAddress?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val subtitle = listOfNotNull(
                streetLine?.takeIf { !primaryName.contains(it, ignoreCase = true) },
                addr?.municipality?.takeIf { !primaryName.contains(it, ignoreCase = true) },
                addr?.countrySubdivision?.takeIf { it != addr.municipality && !primaryName.contains(it, ignoreCase = true) },
            ).filter { it.isNotBlank() }.distinct().joinToString(", ")

            PlaceSearchResult(
                name = primaryName,
                subtitle = subtitle,
                lat = pos.lat,
                lon = pos.lon,
                distanceMeters = dto.dist?.roundToInt(),
            )
        }
    }

    internal fun parseReverseGeocodeJson(body: String): String? =
        parseReverseGeocodeDetailedJson(body)?.fullAddress

    internal fun parseReverseGeocodeDetailedJson(body: String): ReverseGeocodeResult? {
        val response = json.decodeFromString<TomTomReverseResponse>(body)
        val addr = response.addresses.firstOrNull()?.address ?: return null
        val streetOnly = addr.streetName?.trim()?.takeIf { it.isNotEmpty() }
        val streetAndNum = addr.streetNameAndNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(addr.streetName, addr.streetNumber)
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .takeIf { it.isNotBlank() }
        val fullAddress = streetAndNum
            ?: addr.freeformAddress?.split(',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.take(2)
                ?.joinToString(", ")
                ?.takeIf { it.isNotEmpty() }
            ?: return null
        val city = addr.municipality?.trim()?.takeIf { it.isNotEmpty() }
        return ReverseGeocodeResult(
            streetName = streetOnly,
            fullAddress = fullAddress,
            city = city,
        )
    }

    internal fun mapLaneDirection(raw: String): LaneDirection? = when (raw.uppercase(Locale.ROOT)) {
        "STRAIGHT" -> LaneDirection.STRAIGHT
        "SLIGHT_LEFT" -> LaneDirection.SLIGHT_LEFT
        "LEFT" -> LaneDirection.LEFT
        "SHARP_LEFT" -> LaneDirection.SHARP_LEFT
        "LEFT_U_TURN" -> LaneDirection.LEFT_U_TURN
        "SLIGHT_RIGHT" -> LaneDirection.SLIGHT_RIGHT
        "RIGHT" -> LaneDirection.RIGHT
        "SHARP_RIGHT" -> LaneDirection.SHARP_RIGHT
        "RIGHT_U_TURN" -> LaneDirection.RIGHT_U_TURN
        else -> null
    }

    internal fun mapTomTomManeuver(maneuver: String, roundaboutExit: Int?): Pair<ManeuverType, String> {
        val code = maneuver.uppercase(Locale.ROOT)
        return when {
            code == "DEPART" -> ManeuverType.DEPART to "Начало маршрута"
            code.startsWith("WAYPOINT") -> ManeuverType.WAYPOINT to "Промежуточная точка"
            code.startsWith("ARRIVE") -> ManeuverType.ARRIVE to "Прибытие"
            code == "MAKE_UTURN" || code.contains("UTURN") -> ManeuverType.UTURN to "Разворот"
            code.startsWith("ROUNDABOUT") -> {
                val label = if (roundaboutExit != null && roundaboutExit > 0) {
                    "$roundaboutExit-й съезд"
                } else {
                    "Круговое движение"
                }
                ManeuverType.ROUNDABOUT to label
            }
            code == "SHARP_LEFT" -> ManeuverType.SHARP_LEFT to "Резко налево"
            code == "TURN_LEFT" -> ManeuverType.TURN_LEFT to "Налево"
            code == "KEEP_LEFT" || code == "BEAR_LEFT" || code == "MOTORWAY_EXIT_LEFT" ||
                code.endsWith("_LEFT") -> ManeuverType.SLIGHT_LEFT to "Держитесь левее"
            code == "SHARP_RIGHT" -> ManeuverType.SHARP_RIGHT to "Резко направо"
            code == "TURN_RIGHT" -> ManeuverType.TURN_RIGHT to "Направо"
            code == "KEEP_RIGHT" || code == "BEAR_RIGHT" || code == "MOTORWAY_EXIT_RIGHT" ||
                code.endsWith("_RIGHT") -> ManeuverType.SLIGHT_RIGHT to "Держитесь правее"
            else -> ManeuverType.STRAIGHT to "Прямо"
        }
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

    companion object {
        private const val USER_AGENT = "CarLauncherRK3326/1.7 (Android; TomTom)"
    }
}
