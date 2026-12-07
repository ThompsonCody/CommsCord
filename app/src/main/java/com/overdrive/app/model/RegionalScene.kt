package com.overdrive.app.model

import kotlin.math.floor

enum class SceneStatus { Idle, Loading, Unavailable }

data class SceneKey(val region: String)
data class CachedScene(val key: SceneKey, val image: ArtworkImageRef)

// Broad scenic areas, independent of road names, map downloads, or reverse-geocoding services.
internal object SceneRegions {
    private data class Area(val id: String, val south: Double, val north: Double, val west: Double, val east: Double) {
        fun contains(lat: Double, lon: Double, margin: Double = 0.0) =
            lat in south - margin..north + margin && lon in west - margin..east + margin
    }

    private val areas = listOf(
        Area("ca-bc-shuswap", 50.52, 51.29, -119.82, -118.72),
        Area("ca-bc-metro-vancouver", 49.00, 49.49, -123.32, -122.42),
        Area("ca-bc-fraser-valley", 49.00, 49.54, -122.42, -121.32),
        Area("ca-bc-okanagan", 49.00, 50.52, -119.93, -118.90),
        Area("ca-bc-kamloops", 50.48, 51.00, -120.83, -119.82),
    )
    private val cellPattern = Regex("cell-(0|[1-9][0-9]{0,2})-(0|[1-9][0-9]{0,2})")
    private const val BOUNDARY_MARGIN_DEGREES = 0.025

    fun isKnownKey(key: String): Boolean = areas.any { it.id == key } || cellBounds(key) != null

    fun resolve(lat: Double, lon: Double, previous: String? = null): String? {
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        areas.firstOrNull { it.id == previous && it.contains(lat, lon, BOUNDARY_MARGIN_DEGREES) }?.let { return it.id }
        areas.firstOrNull { it.contains(lat, lon) }?.let { return it.id }
        previous?.let(::cellBounds)?.takeIf { it.contains(lat, lon, BOUNDARY_MARGIN_DEGREES) }?.let { return it.id }
        val row = floor(lat + 90).toInt().coerceIn(0, 179)
        val col = floor(lon + 180).toInt().coerceIn(0, 359)
        return "cell-$row-$col"
    }

    private fun cellBounds(key: String): Area? {
        val (rowText, columnText) = cellPattern.matchEntire(key)?.destructured ?: return null
        val row = rowText.toInt()
        val column = columnText.toInt()
        if (row >= 180 || column >= 360) return null
        return Area(key, row - 90.0, row - 89.0, column - 180.0, column - 179.0)
    }
}

/** Holds a confirmed area across boundary jitter and ignores isolated or out-of-order fixes. */
internal class SceneRegionTracker(initialRegion: String? = null) {
    private data class Candidate(val region: String, val firstAtMillis: Long, val fixes: Int = 1)

    private var current = initialRegion
    private var candidate: Candidate? = null
    private var lastFixAtMillis: Long? = null

    fun addFix(lat: Double, lon: Double, atMillis: Long): String? {
        val previousFix = lastFixAtMillis
        if (previousFix != null && atMillis <= previousFix) return current
        val area = SceneRegions.resolve(lat, lon, current) ?: return current
        if (previousFix != null && atMillis - previousFix >= MAX_FIX_GAP_MILLIS) candidate = null
        lastFixAtMillis = atMillis

        if (current == null || current == area) {
            current = area
            candidate = null
        } else {
            val pending = candidate?.takeIf { it.region == area }?.let { it.copy(fixes = it.fixes + 1) }
                ?: Candidate(area, atMillis)
            if (pending.fixes >= MIN_FIXES && atMillis - pending.firstAtMillis >= MIN_CONFIRMATION_MILLIS) {
                current = area
                candidate = null
            } else {
                candidate = pending
            }
        }
        return current
    }

    fun reset() {
        current = null
        candidate = null
        lastFixAtMillis = null
    }

    private companion object {
        const val MIN_FIXES = 3
        const val MIN_CONFIRMATION_MILLIS = 5_000L
        const val MAX_FIX_GAP_MILLIS = 5_000L
    }
}
