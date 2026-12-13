package com.overdrive.app.location

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max

internal data class RoadPoint(val latitude: Double, val longitude: Double)

internal data class MapBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    fun containsWithMargin(point: RoadPoint, marginMeters: Double): Boolean {
        val latitudeMargin = marginMeters / METERS_PER_LATITUDE_DEGREE
        val longitudeMargin = marginMeters / longitudeMetersPerDegree(point.latitude)
        return point.latitude in (south + latitudeMargin)..(north - latitudeMargin) &&
            point.longitude in (west + longitudeMargin)..(east - longitudeMargin)
    }
}

internal enum class RoadDirection { Both, Forward, Backward }

internal data class RoadSegment(
    val start: RoadPoint,
    val end: RoadPoint,
    val forwardLimitKmh: Int?,
    val backwardLimitKmh: Int?,
    val direction: RoadDirection = RoadDirection.Both,
    val roadName: String? = null,
)

internal data class RoadMatch(val limitKmh: Int?, val roadName: String?, val previousRoadPlausible: Boolean = false)

/** A nearby road without limit data still counts as a candidate when deciding if a match is clear. */
internal class RoadIndex(private val bounds: MapBounds, segments: List<RoadSegment>) {
    val hasRoadNames = segments.any { it.roadName != null }
    private val cells = buildMap<Long, MutableList<RoadSegment>> {
        for (segment in segments) {
            val rows = cellsBetween(segment.start.latitude, segment.end.latitude)
            val columns = cellsBetween(segment.start.longitude, segment.end.longitude)
            for (row in rows) {
                for (column in columns) {
                    getOrPut(cellKey(row, column)) { mutableListOf() }.add(segment)
                }
            }
        }
    }

    fun match(
        point: RoadPoint,
        accuracyMeters: Double,
        headingDegrees: Double?,
        previousRoad: String? = null,
    ): RoadMatch? {
        if (accuracyMeters !in 0.0..MAX_POSITION_ERROR_METERS || !bounds.containsWithMargin(point, PACK_EDGE_MARGIN)) {
            return null
        }

        val searchRadius = max(28.0, accuracyMeters * 2)
        val candidates = nearbySegments(point, searchRadius).mapNotNull { segment ->
            segment.candidate(point, headingDegrees)?.takeIf { it.distanceMeters <= searchRadius }
        }
        val closest = candidates.minByOrNull { it.distanceMeters } ?: return null
        if (closest.distanceMeters > max(12.0, accuracyMeters * 1.25)) return null
        val ambiguityDistance = closest.distanceMeters + max(9.0, accuracyMeters)
        val alternatives = candidates.filter { it.distanceMeters <= ambiguityDistance }
        return RoadMatch(
            limitKmh = closest.limitKmh.takeUnless { limit -> alternatives.any { it.limitKmh != limit } },
            roadName = closest.roadName.takeUnless { name -> alternatives.any { it.roadName != name } },
            previousRoadPlausible = previousRoad != null && alternatives.any { it.roadName == previousRoad },
        )
    }

    private fun nearbySegments(point: RoadPoint, radiusMeters: Double): Set<RoadSegment> {
        val latitudeOffset = radiusMeters / METERS_PER_LATITUDE_DEGREE
        val longitudeOffset = radiusMeters / longitudeMetersPerDegree(point.latitude)
        return buildSet {
            for (row in cellsBetween(point.latitude - latitudeOffset, point.latitude + latitudeOffset)) {
                for (column in cellsBetween(point.longitude - longitudeOffset, point.longitude + longitudeOffset)) {
                    cells[cellKey(row, column)]?.let { addAll(it) }
                }
            }
        }
    }
}

private data class RoadCandidate(val distanceMeters: Double, val limitKmh: Int?, val roadName: String?)

private fun RoadSegment.candidate(point: RoadPoint, heading: Double?): RoadCandidate? {
    val startOffset = offsetMeters(point, start)
    val endOffset = offsetMeters(point, end)
    val edge = Offset(endOffset.east - startOffset.east, endOffset.north - startOffset.north)
    val lengthSquared = edge.east * edge.east + edge.north * edge.north
    if (lengthSquared == 0.0) return null
    val projection = (-(startOffset.east * edge.east + startOffset.north * edge.north) / lengthSquared)
        .coerceIn(0.0, 1.0)
    val distance = hypot(startOffset.east + projection * edge.east, startOffset.north + projection * edge.north)

    if (heading == null) {
        val limit = when (direction) {
            RoadDirection.Forward -> forwardLimitKmh
            RoadDirection.Backward -> backwardLimitKmh
            RoadDirection.Both -> forwardLimitKmh?.takeIf { it == backwardLimitKmh }
        }
        return RoadCandidate(distance, limit, roadName)
    }

    val forwardHeading = edge.headingDegrees()
    val limit = when {
        direction != RoadDirection.Backward && headingsAgree(heading, forwardHeading) -> forwardLimitKmh
        direction != RoadDirection.Forward && headingsAgree(heading, (forwardHeading + 180.0) % 360.0) -> backwardLimitKmh
        else -> return null
    }
    return RoadCandidate(distance, limit, roadName)
}

internal data class Offset(val east: Double, val north: Double) {
    val distanceMeters: Double get() = hypot(east, north)

    fun headingDegrees(): Double = (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0
}

internal fun offsetMeters(from: RoadPoint, to: RoadPoint) = Offset(
    east = (to.longitude - from.longitude) * longitudeMetersPerDegree(from.latitude),
    north = (to.latitude - from.latitude) * METERS_PER_LATITUDE_DEGREE,
)

private fun headingsAgree(first: Double, second: Double): Boolean =
    abs((first - second + 540.0) % 360.0 - 180.0) <= 50.0

private fun longitudeMetersPerDegree(latitude: Double): Double =
    METERS_PER_LATITUDE_DEGREE * cos(Math.toRadians(latitude))

private fun cellsBetween(first: Double, second: Double): IntRange =
    floor(minOf(first, second) * CELLS_PER_DEGREE).toInt()..floor(maxOf(first, second) * CELLS_PER_DEGREE).toInt()

private fun cellKey(row: Int, column: Int): Long = (row.toLong() shl 32) or (column.toLong() and 0xFFFFFFFFL)

internal const val MAX_POSITION_ERROR_METERS = 24.0
private const val METERS_PER_LATITUDE_DEGREE = 111_195.0
private const val CELLS_PER_DEGREE = 200.0
private const val PACK_EDGE_MARGIN = 70.0
