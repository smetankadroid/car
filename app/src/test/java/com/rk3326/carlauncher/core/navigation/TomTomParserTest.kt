package com.rk3326.carlauncher.core.navigation

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TomTomParserTest {
    private val client = TomTomClient(OkHttpClient())

    @Test
    fun parseRoutesJson_parsesAlternativesTrafficDelayAndInstructions() {
        val json = """
            {
              "routes": [
                {
                  "summary": {
                    "lengthInMeters": 6200,
                    "travelTimeInSeconds": 900,
                    "trafficDelayInSeconds": 240
                  },
                  "legs": [
                    {
                      "points": [
                        {"latitude": 55.7510, "longitude": 37.6180},
                        {"latitude": 55.7550, "longitude": 37.6200},
                        {"latitude": 55.7600, "longitude": 37.6250}
                      ]
                    }
                  ],
                  "guidance": {
                    "instructions": [
                      {
                        "routeOffsetInMeters": 0,
                        "pointIndex": 0,
                        "maneuver": "DEPART",
                        "message": "Выезжайте на Тверскую улицу",
                        "street": "Тверская улица"
                      },
                      {
                        "routeOffsetInMeters": 1200,
                        "pointIndex": 1,
                        "maneuver": "ROUNDABOUT_RIGHT",
                        "roundaboutExitNumber": 2,
                        "message": "На круге второй съезд",
                        "street": "Садовое кольцо"
                      },
                      {
                        "routeOffsetInMeters": 6200,
                        "pointIndex": 2,
                        "maneuver": "ARRIVE",
                        "message": "Вы прибыли"
                      }
                    ]
                  }
                },
                {
                  "summary": {
                    "lengthInMeters": 5400,
                    "travelTimeInSeconds": 720,
                    "trafficDelayInSeconds": 60
                  },
                  "legs": [
                    {
                      "points": [
                        {"latitude": 55.7510, "longitude": 37.6180},
                        {"latitude": 55.7600, "longitude": 37.6250}
                      ]
                    }
                  ],
                  "guidance": {
                    "instructions": [
                      {
                        "routeOffsetInMeters": 0,
                        "point": {"latitude": 55.7510, "longitude": 37.6180},
                        "maneuver": "TURN_LEFT",
                        "street": "Бульварное кольцо"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val routes = client.parseRoutesJson(
            body = json,
            destLat = 55.7600,
            destLon = 37.6250,
            destinationName = "Центр",
        )

        assertEquals(2, routes.size)
        // Sorted by travelTimeInSeconds ascending (720s first, then 900s)
        assertEquals(720.0, routes[0].totalDurationSeconds, 0.01)
        assertEquals(60, routes[0].trafficDelaySeconds)
        assertEquals(ManeuverType.TURN_LEFT, routes[0].steps[0].maneuver)
        assertEquals("Налево", routes[0].steps[0].instructionRu)

        val second = routes[1]
        assertEquals(900.0, second.totalDurationSeconds, 0.01)
        assertEquals(240, second.trafficDelaySeconds)
        assertEquals(3, second.geometry.size)
        assertEquals(3, second.steps.size)
        assertEquals(ManeuverType.DEPART, second.steps[0].maneuver)
        assertEquals(1200.0, second.steps[0].distanceMeters, 0.01)
        assertEquals(ManeuverType.ROUNDABOUT, second.steps[1].maneuver)
        assertEquals("2-й съезд", second.steps[1].instructionRu)
        assertEquals(2, second.steps[1].roundaboutExit)
        assertEquals(1, second.steps[1].shapeIndex)
        assertEquals(5000.0, second.steps[1].distanceMeters, 0.01)
        assertEquals(ManeuverType.ARRIVE, second.steps[2].maneuver)
    }

    @Test
    fun parseSearchJson_extractsPoiSubtitleAndDistance() {
        val json = """
            {
              "results": [
                {
                  "dist": 412.6,
                  "poi": {"name": "Кофемания"},
                  "address": {
                    "streetNameAndNumber": "Большая Никитская, 13",
                    "municipality": "Москва",
                    "countrySubdivision": "Москва"
                  },
                  "position": {"lat": 55.7565, "lon": 37.6032}
                },
                {
                  "dist": 1850.2,
                  "address": {
                    "streetName": "улица Арбат",
                    "streetNumber": "24",
                    "municipality": "Москва",
                    "countrySubdivision": "Центральный округ"
                  },
                  "position": {"lat": 55.7495, "lon": 37.5910}
                }
              ]
            }
        """.trimIndent()

        val results = client.parseSearchJson(json)
        assertEquals(2, results.size)

        assertEquals("Кофемания", results[0].name)
        assertEquals("Большая Никитская, 13, Москва", results[0].subtitle)
        assertEquals(413, results[0].distanceMeters)
        assertEquals(55.7565, results[0].lat, 1e-6)

        assertEquals("улица Арбат, 24", results[1].name)
        assertEquals("Москва, Центральный округ", results[1].subtitle)
        assertEquals(1850, results[1].distanceMeters)
    }

    @Test
    fun parseReverseGeocodeJson_returnsRussianStreetAndHouseOrFallback() {
        val streetJson = """
            {
              "addresses": [
                {
                  "address": {
                    "streetName": "Тверская улица",
                    "streetNumber": "12",
                    "municipality": "Москва",
                    "freeformAddress": "Тверская улица, 12, Москва, Россия"
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals("Тверская улица, 12", client.parseReverseGeocodeJson(streetJson))

        val freeformJson = """
            {
              "addresses": [
                {
                  "address": {
                    "freeformAddress": "Красная площадь, Москва, Россия"
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals("Красная площадь, Москва", client.parseReverseGeocodeJson(freeformJson))

        assertNull(client.parseReverseGeocodeJson("""{"addresses":[]}"""))
    }

    @Test
    fun mapTomTomManeuver_mapsKeyCodesToRussianLabels() {
        assertEquals(ManeuverType.SHARP_LEFT to "Резко налево", client.mapTomTomManeuver("SHARP_LEFT", null))
        assertEquals(ManeuverType.SLIGHT_RIGHT to "Держитесь правее", client.mapTomTomManeuver("KEEP_RIGHT", null))
        assertEquals(ManeuverType.UTURN to "Разворот", client.mapTomTomManeuver("MAKE_UTURN", null))
        assertEquals(ManeuverType.ROUNDABOUT to "Круговое движение", client.mapTomTomManeuver("ROUNDABOUT_LEFT", null))
        assertNotNull(client.mapTomTomManeuver("ARRIVE_RIGHT", null))
        assertEquals(ManeuverType.ARRIVE to "Прибытие", client.mapTomTomManeuver("ARRIVE_RIGHT", null))
    }

    @Test
    fun parseRoutesJson_extractsSpeedLimitSections() {
        val json = """
            {
              "routes": [
                {
                  "summary": {
                    "lengthInMeters": 2000,
                    "travelTimeInSeconds": 180,
                    "trafficDelayInSeconds": 0
                  },
                  "legs": [
                    {
                      "points": [
                        {"latitude": 51.7600, "longitude": 55.1000},
                        {"latitude": 51.7650, "longitude": 55.1000},
                        {"latitude": 51.7700, "longitude": 55.1000},
                        {"latitude": 51.7750, "longitude": 55.1000}
                      ]
                    }
                  ],
                  "sections": [
                    {"startPointIndex": 0, "endPointIndex": 1, "sectionType": "TRAFFIC"},
                    {"startPointIndex": 0, "endPointIndex": 1, "sectionType": "SPEED_LIMIT", "maxSpeedLimitInKmh": 60},
                    {"startPointIndex": 2, "endPointIndex": 3, "sectionType": "SPEED_LIMIT", "maxSpeedLimitInKmh": 90}
                  ],
                  "guidance": {"instructions": []}
                }
              ]
            }
        """.trimIndent()

        val routes = client.parseRoutesJson(json, 51.7750, 55.1000, "Оренбург")
        assertEquals(1, routes.size)
        val sections = routes[0].speedLimitSections
        assertEquals(2, sections.size)
        assertEquals(SpeedLimitSection(0, 1, 60), sections[0])
        assertEquals(SpeedLimitSection(2, 3, 90), sections[1])
    }

    @Test
    fun parseSnapSpeedLimitJson_handlesKmphMphAndEmpty() {
        val kmphJson = """
            {
              "route": [
                {"properties": {"id": "1", "speedLimits": {"value": 60, "unit": "kmph"}}},
                {"properties": {"id": "2", "speedLimits": {"value": 90, "unit": "kmph"}}}
              ]
            }
        """.trimIndent()
        assertEquals(90, client.parseSnapSpeedLimitJson(kmphJson))

        val mphJson = """
            {
              "route": [
                {"properties": {"id": "1", "speedLimits": {"value": 35, "unit": "mph"}}}
              ]
            }
        """.trimIndent()
        // 35 mph = 56.3269 km/h -> rounds to 55
        assertEquals(55, client.parseSnapSpeedLimitJson(mphJson))

        assertNull(client.parseSnapSpeedLimitJson("""{"route":[]}"""))
        assertNull(client.parseSnapSpeedLimitJson(""))
    }

    @Test
    fun parseRoutesJson_extractsLanesAndMultiLegWaypoints() {
        val json = """
            {
              "routes": [
                {
                  "summary": {
                    "lengthInMeters": 3000,
                    "travelTimeInSeconds": 300,
                    "trafficDelayInSeconds": 0
                  },
                  "legs": [
                    {
                      "points": [
                        {"latitude": 51.7600, "longitude": 55.1000},
                        {"latitude": 51.7650, "longitude": 55.1000}
                      ]
                    },
                    {
                      "points": [
                        {"latitude": 51.7650, "longitude": 55.1000},
                        {"latitude": 51.7700, "longitude": 55.1000}
                      ]
                    }
                  ],
                  "sections": [
                    {
                      "startPointIndex": 1,
                      "endPointIndex": 2,
                      "sectionType": "LANES",
                      "lanes": [
                        {"directions": ["STRAIGHT"]},
                        {"directions": ["STRAIGHT", "RIGHT"], "follow": "RIGHT"}
                      ]
                    }
                  ],
                  "guidance": {
                    "instructions": [
                      {
                        "routeOffsetInMeters": 0,
                        "pointIndex": 0,
                        "maneuver": "DEPART",
                        "street": "ул. Чкалова"
                      },
                      {
                        "routeOffsetInMeters": 1000,
                        "pointIndex": 1,
                        "maneuver": "WAYPOINT_REACHED",
                        "street": "ул. Чкалова"
                      },
                      {
                        "routeOffsetInMeters": 3000,
                        "pointIndex": 3,
                        "maneuver": "ARRIVE"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val wp = RouteWaypoint("wp1", "АЗС", "", 51.7650, 55.1000)
        val routes = client.parseRoutesJson(json, 51.7700, 55.1000, "Финиш", waypoints = listOf(wp))
        assertEquals(1, routes.size)
        val route = routes[0]
        // Verbatim concatenation preserves all 4 vertices so indices stay aligned
        assertEquals(4, route.geometry.size)
        assertEquals(listOf(1), route.waypointVertexIndices)
        assertEquals(ManeuverType.WAYPOINT, route.steps[1].maneuver)
        assertEquals(1, route.laneSections.size)
        val lanes = route.laneSections[0].lanes
        assertEquals(2, lanes.size)
        assertEquals(false, lanes[0].isRecommended)
        assertEquals(true, lanes[1].isRecommended)
        assertEquals(LaneDirection.RIGHT, lanes[1].followDirection)
    }

    @Test
    fun parseReverseGeocodeDetailedJson_extractsStreetFullAddressAndCity() {
        val json = """
            {
              "addresses": [
                {
                  "address": {
                    "streetName": "проспект Победы",
                    "streetNumber": "118",
                    "municipality": "Оренбург",
                    "freeformAddress": "проспект Победы, 118, Оренбург, Россия"
                  }
                }
              ]
            }
        """.trimIndent()
        val detailed = client.parseReverseGeocodeDetailedJson(json)
        assertNotNull(detailed)
        assertEquals("проспект Победы", detailed!!.streetName)
        assertEquals("проспект Победы, 118", detailed.fullAddress)
        assertEquals("Оренбург", detailed.city)
    }
}
