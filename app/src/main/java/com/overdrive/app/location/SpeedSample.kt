package com.overdrive.app.location

import kotlin.math.roundToInt

internal const val SPEED_FRESHNESS_MILLIS = 5_000L
private const val MAX_SPEED_UNCERTAINTY_METERS_PER_SECOND = 3f

internal fun usableSpeedKmh(
    speedMetersPerSecond: Float?,
    accuracyMetersPerSecond: Float?,
    ageMillis: Long,
): Int? {
    if (ageMillis !in 0 until SPEED_FRESHNESS_MILLIS || speedMetersPerSecond == null) return null
    if (!speedMetersPerSecond.isFinite() || speedMetersPerSecond < 0f) return null
    if (accuracyMetersPerSecond != null && accuracyMetersPerSecond !in 0f..MAX_SPEED_UNCERTAINTY_METERS_PER_SECOND) {
        return null
    }
    return (speedMetersPerSecond * 3.6).roundToInt()
}
