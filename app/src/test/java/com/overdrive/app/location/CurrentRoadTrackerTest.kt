package com.overdrive.app.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrentRoadTrackerTest {
    private val intersection = RoadPoint(50.7, -119.3)
    private val index = RoadIndex(
        MapBounds(50.5, -119.8, 50.94, -118.9),
        listOf(
            RoadSegment(RoadPoint(50.7, -119.302), RoadPoint(50.7, -119.298), 50, 50, roadName = "Main Street"),
            RoadSegment(RoadPoint(50.698, -119.3), RoadPoint(50.702, -119.3), 50, 50, roadName = "Cross Street"),
        ),
    )

    @Test
    fun crossingWithTheSameLimitKeepsTheApproachStreetThroughAmbiguityAndBriefWrongHeading() {
        assertEquals(RoadMatch(50, null), index.match(intersection, 5.0, null))
        val matcher = RoadLimitMatcher(index)
        val road = CurrentRoadTracker()
        val fixes = listOf(
            RoadFix(RoadPoint(50.7, -119.3008), 1_000, 5.0, 90.0),
            RoadFix(RoadPoint(50.7, -119.3004), 2_000, 5.0, 90.0),
            RoadFix(intersection, 3_000, 5.0, 0.0),
            RoadFix(RoadPoint(50.7, -119.2996), 4_000, 5.0, 90.0),
        )
        assertEquals(
            listOf(null, "Main Street", "Main Street", "Main Street"),
            fixes.map { fix ->
                road.addFix(fix, matcher.update(fix)?.roadName)
                road.current(fix.elapsedMillis)?.name
            },
        )
    }

    @Test
    fun turnChangesDirectlyToNewStreetAfterConsecutiveMovingFixes() {
        val matcher = RoadLimitMatcher(index)
        val road = CurrentRoadTracker()
        val fixes = listOf(
            RoadFix(RoadPoint(50.7, -119.3008), 1_000, 5.0, 90.0),
            RoadFix(RoadPoint(50.7, -119.3004), 2_000, 5.0, 90.0),
            RoadFix(RoadPoint(50.7002, -119.3), 3_000, 5.0, 0.0),
            RoadFix(RoadPoint(50.7004, -119.3), 4_000, 5.0, 0.0),
            RoadFix(RoadPoint(50.7006, -119.3), 5_000, 5.0, 0.0),
        )
        assertEquals(
            listOf(null, "Main Street", "Main Street", "Main Street", "Cross Street"),
            fixes.map { fix ->
                road.addFix(fix, matcher.update(fix)?.roadName)
                road.current(fix.elapsedMillis)?.name
            },
        )
    }

    @Test
    fun freshAmbiguousFixesAtARedLightKeepTheApproachStreet() {
        val road = CurrentRoadTracker()
        val fix = RoadFix(intersection, 1_000, 5.0, 90.0)
        road.addFix(fix, index.match(intersection, 5.0, 90.0)?.roadName)
        road.addFix(fix.copy(elapsedMillis = 2_000), index.match(intersection, 5.0, 90.0)?.roadName)
        for (second in 3L..20L) {
            val stop = fix.copy(elapsedMillis = second * 1_000, headingDegrees = null)
            val approach = road.current(stop.elapsedMillis)?.name
            val match = index.match(intersection, 5.0, null, approach)
            road.addFix(stop, match?.roadName, match?.previousRoadPlausible == true)
        }
        assertEquals("Main Street", road.current(20_000)?.name)
        assertNull(road.current(32_000))
    }

    @Test
    fun repeatedStationaryCandidatesDoNotSwitchAndTrackingEventuallyExpires() {
        val road = CurrentRoadTracker()
        val fix = RoadFix(intersection, 1_000, 5.0)
        road.addFix(fix, "Main Street")
        road.addFix(fix.copy(elapsedMillis = 2_000), "Main Street")
        for (second in 3L..6L) {
            road.addFix(fix.copy(elapsedMillis = second * 1_000), "Cross Street")
        }
        road.forgetCandidate()
        assertEquals("Main Street", road.current(13_999)?.name)
        assertNull(road.current(14_000))
        road.reset()
        assertNull(road.current(2_001))
    }
}
