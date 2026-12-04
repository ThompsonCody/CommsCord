package com.overdrive.app.location

internal data class RoadFix(
    val point: RoadPoint,
    val elapsedMillis: Long,
    val accuracyMeters: Double,
    val headingDegrees: Double? = null,
)

/** Require two fresh, agreeing fixes before displaying a limit. Release it as soon as a fix is ambiguous. */
internal class RoadLimitMatcher(private val index: RoadIndex) {
    private var previousFix: RoadFix? = null
    private var headingAnchor: RoadFix? = null
    private var previousLimit: Int? = null

    fun update(fix: RoadFix): Int? {
        if (fix.accuracyMeters !in 0.0..MAX_POSITION_ERROR_METERS) {
            reset()
            return null
        }

        val last = previousFix
        if (last != null && fix.elapsedMillis - last.elapsedMillis !in 1 until SPEED_FRESHNESS_MILLIS) {
            reset()
            if (fix.elapsedMillis <= last.elapsedMillis) return null
        }

        val heading = fix.headingDegrees ?: courseFromRecentMovement(fix)
        val limit = index.mappedLimit(fix.point, fix.accuracyMeters, heading)
        val confirmed = limit?.takeIf { it == previousLimit }
        previousLimit = limit
        previousFix = fix
        return confirmed
    }

    fun reset() {
        previousFix = null
        headingAnchor = null
        previousLimit = null
    }

    private fun courseFromRecentMovement(fix: RoadFix): Double? {
        val anchor = headingAnchor
        if (anchor == null || fix.elapsedMillis - anchor.elapsedMillis >= SPEED_FRESHNESS_MILLIS) {
            headingAnchor = fix
            return null
        }
        val offset = offsetMeters(anchor.point, fix.point)
        val minimumMotion = maxOf(14.0, anchor.accuracyMeters + fix.accuracyMeters)
        if (offset.distanceMeters < minimumMotion) return null
        headingAnchor = fix
        return offset.headingDegrees()
    }
}
