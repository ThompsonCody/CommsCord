package com.overdrive.app.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoadLimitMatcherTest {
    private val center = RoadPoint(50.7, -119.3)
    private val bounds = MapBounds(50.5, -119.8, 50.94, -118.90)

    @Test
    fun nearbyRoadWithUnknownOrDifferentLimitPreventsAGuess() {
        val mainRoad = eastWest(latitude = 50.7, limit = 60)
        val frontageRoad = eastWest(latitude = 50.70006, limit = 40)
        val untaggedRoad = eastWest(latitude = 50.70006, limit = null)
        assertNull(RoadIndex(bounds, listOf(mainRoad, frontageRoad)).match(center, 8.0, 90.0)?.limitKmh)
        assertNull(RoadIndex(bounds, listOf(mainRoad, untaggedRoad)).match(center, 8.0, 90.0)?.limitKmh)
    }

    @Test
    fun directionSelectsTheRelevantLimitAndCanResolveACrossing() {
        val mainRoad = eastWest(latitude = 50.7, limit = 60).copy(backwardLimitKmh = 40)
        val crossing = RoadSegment(RoadPoint(50.699, -119.3), RoadPoint(50.701, -119.3), 30, 30)
        val index = RoadIndex(bounds, listOf(mainRoad, crossing))
        assertEquals(60, index.match(center, 6.0, 90.0)?.limitKmh)
        assertEquals(40, index.match(center, 6.0, 270.0)?.limitKmh)
        assertEquals(30, index.match(center, 6.0, 0.0)?.limitKmh)
        assertNull(index.match(center, 6.0, null)?.limitKmh)
    }

    @Test
    fun outsideCoverageAndInaccurateFixesDoNotShowALimit() {
        val index = RoadIndex(bounds, listOf(eastWest(latitude = 50.7, limit = 60)))
        assertNull(index.match(center, 40.0, 90.0))
        assertNull(index.match(RoadPoint(50.7, -119.80001), 6.0, 90.0))
        assertNull(index.match(RoadPoint(50.705, -119.3), 6.0, 90.0))
    }

    @Test
    fun confirmationRequiresFreshDistinctFixesAndClearsImmediatelyAfterALoss() {
        val tracker = RoadLimitMatcher(RoadIndex(bounds, listOf(eastWest(latitude = 50.7, limit = 60))))
        val fix = RoadFix(center, 1_000, 5.0, 90.0)
        assertNull(tracker.update(fix)?.limitKmh)
        assertNull(tracker.update(fix)?.limitKmh)
        assertNull(tracker.update(fix.copy(elapsedMillis = 2_000))?.limitKmh)
        assertEquals(60, tracker.update(fix.copy(elapsedMillis = 3_000))?.limitKmh)
        assertNull(tracker.update(fix.copy(elapsedMillis = 4_000, accuracyMeters = 30.0))?.limitKmh)
        assertNull(tracker.update(fix.copy(elapsedMillis = 5_000))?.limitKmh)
        assertEquals(60, tracker.update(fix.copy(elapsedMillis = 6_000))?.limitKmh)
        assertNull(tracker.update(fix.copy(elapsedMillis = 11_000))?.limitKmh)
    }

    @Test
    fun movementCanEstablishCourseWhenAndroidDoesNotProvideBearing() {
        val road = eastWest(latitude = 50.7, limit = 60).copy(backwardLimitKmh = 40)
        val tracker = RoadLimitMatcher(RoadIndex(bounds, listOf(road)))
        val fix = RoadFix(center, 1_000, 3.0)
        assertNull(tracker.update(fix)?.limitKmh)
        assertNull(tracker.update(fix.copy(point = center.copy(longitude = -119.2997), elapsedMillis = 2_000))?.limitKmh)
        assertEquals(60, tracker.update(fix.copy(point = center.copy(longitude = -119.2994), elapsedMillis = 3_000))?.limitKmh)
    }

    private fun eastWest(latitude: Double, limit: Int?) = RoadSegment(
        start = RoadPoint(latitude, -119.301),
        end = RoadPoint(latitude, -119.299),
        forwardLimitKmh = limit,
        backwardLimitKmh = limit,
    )
}
