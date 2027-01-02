package com.rk3326.carlauncher.core.navigation

import kotlinx.serialization.Serializable

data class RoutePoint(
    val lat: Double,
    val lon: Double,
)

@Serializable
data class SavedPlace(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val lat: Double,
    val lon: Double,
)

data class SpeedLimitSection(
    val startPointIndex: Int,
    val endPointIndex: Int,
    val speedLimitKmh: Int,
)

enum class LaneDirection {
    STRAIGHT,
    SLIGHT_LEFT,
    LEFT,
    SHARP_LEFT,
    LEFT_U_TURN,
    SLIGHT_RIGHT,
    RIGHT,
    SHARP_RIGHT,
    RIGHT_U_TURN,
}

data class LaneGuidanceItem(
    val directions: List<LaneDirection>,
    val followDirection: LaneDirection? = null,
) {
    val isRecommended: Boolean get() = followDirection != null
}

data class LaneSection(
    val startPointIndex: Int,
    val endPointIndex: Int,
    val lanes: List<LaneGuidanceItem>,
)

data class RouteWaypoint(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val lat: Double,
    val lon: Double,
)

data class RouteSummaryEta(
    val durationSeconds: Int,
    val distanceMeters: Int,
    val trafficDelaySeconds: Int = 0,
)

data class ReverseGeocodeResult(
    val streetName: String?,
    val fullAddress: String,
    val city: String? = null,
)

enum class ManeuverType {
    DEPART,
    STRAIGHT,
    TURN_LEFT,
    TURN_RIGHT,
    SLIGHT_LEFT,
    SLIGHT_RIGHT,
    SHARP_LEFT,
    SHARP_RIGHT,
    UTURN,
    ROUNDABOUT,
    WAYPOINT,
    ARRIVE,
}

data class RouteStep(
    val instructionRu: String,
    val roadName: String,
    val maneuver: ManeuverType,
    val distanceMeters: Double,
    val targetLat: Double,
    val targetLon: Double,
    val shapeIndex: Int = -1,
    val verbalInstructionRu: String = "",
    val roundaboutExit: Int? = null,
)

data class NavigationRoute(
    val destinationName: String,
    val destLat: Double,
    val destLon: Double,
    val geometry: List<RoutePoint>,
    val steps: List<RouteStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val trafficDelaySeconds: Int = 0,
    val speedLimitSections: List<SpeedLimitSection> = emptyList(),
    val laneSections: List<LaneSection> = emptyList(),
    val waypoints: List<RouteWaypoint> = emptyList(),
    val waypointVertexIndices: List<Int> = emptyList(),
)

sealed interface TomTomKeyState {
    data object NotConfigured : TomTomKeyState
    data object Checking : TomTomKeyState
    data object Valid : TomTomKeyState
    data class Invalid(val message: String) : TomTomKeyState
}

data class RoutePreviewState(
    val destinationName: String,
    val destinationSubtitle: String,
    val destLat: Double,
    val destLon: Double,
    val routes: List<NavigationRoute>,
    val selectedIndex: Int = 0,
    val waypoints: List<RouteWaypoint> = emptyList(),
) {
    val selectedRoute: NavigationRoute?
        get() = routes.getOrNull(selectedIndex) ?: routes.firstOrNull()
}

data class PickedMapPoint(
    val lat: Double,
    val lon: Double,
    val label: String,
)

data class ActiveNavigationState(
    val route: NavigationRoute,
    val remainingDistanceMeters: Int,
    val remainingDurationSeconds: Int,
    val nextStep: RouteStep?,
    val distanceToNextStepMeters: Int,
    val isRerouting: Boolean = false,
    val hasArrived: Boolean = false,
    val followingStep: RouteStep? = null,
    val distanceBetweenNextAndFollowingMeters: Int = 0,
    val snappedLat: Double = 0.0,
    val snappedLon: Double = 0.0,
    val snappedBearingDeg: Float? = null,
    val remainingGeometry: List<RoutePoint> = emptyList(),
    val currentSpeedLimitKmh: Int? = null,
    val activeLanes: List<LaneGuidanceItem> = emptyList(),
    val currentRoadName: String? = null,
    val nextWaypoint: RouteWaypoint? = null,
    val nextWaypointIndex: Int? = null,
    val distanceToNextWaypointMeters: Int? = null,
    val durationToNextWaypointSeconds: Int? = null,
)

data class PlaceSearchResult(
    val name: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
    val distanceMeters: Int? = null,
)
