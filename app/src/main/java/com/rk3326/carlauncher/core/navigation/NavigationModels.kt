package com.rk3326.carlauncher.core.navigation

data class RoutePoint(
    val lat: Double,
    val lon: Double,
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
    ARRIVE,
}

data class RouteStep(
    val instructionRu: String,
    val roadName: String,
    val maneuver: ManeuverType,
    val distanceMeters: Double,
    val targetLat: Double,
    val targetLon: Double,
)

data class NavigationRoute(
    val destinationName: String,
    val destLat: Double,
    val destLon: Double,
    val geometry: List<RoutePoint>,
    val steps: List<RouteStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
)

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
)

data class PlaceSearchResult(
    val name: String,
    val subtitle: String,
    val lat: Double,
    val lon: Double,
)
