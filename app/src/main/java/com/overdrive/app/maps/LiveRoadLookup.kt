package com.overdrive.app.maps

import android.os.SystemClock
import com.overdrive.app.location.RoadIndex
import com.overdrive.app.location.RoadPoint
import kotlin.math.cos
import kotlin.math.round
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** A drive-scoped cache. The provider receives rounded areas, while individual fixes are matched locally. */
internal class LiveRoadLookup(private val scope: CoroutineScope) {
    private data class Area(val bounds: DownloadBounds, val index: RoadIndex?, val validUntil: Long)

    private val latest = MutableStateFlow<Area?>(null)
    private val nextRequestAt = MutableStateFlow(0L)
    private var request: Job? = null

    fun indexFor(point: RoadPoint): RoadIndex? {
        val now = SystemClock.elapsedRealtime()
        val area = latest.value?.takeIf {
            now < it.validUntil && point.latitude in it.bounds.south..it.bounds.north &&
                point.longitude in it.bounds.west..it.bounds.east
        }
        if (area == null && request?.isActive != true && now >= nextRequestAt.value) {
            val latitudeStep = 0.018
            val longitudeStep = latitudeStep / cos(Math.toRadians(point.latitude)).coerceAtLeast(0.03)
            val bounds = DownloadBounds.centeredAt(
                round(point.latitude / latitudeStep) * latitudeStep,
                round(point.longitude / longitudeStep) * longitudeStep,
                spanKm = LIVE_SPAN_KM,
            )
            request = scope.launch {
                try {
                    latest.value = Area(bounds, fetchLiveRoadIndex(bounds), SystemClock.elapsedRealtime() + 600_000)
                } catch (error: MapDownloadFailure) {
                    if (error.reason == MapDownloadError.NoMappedLimits) {
                        latest.value = Area(bounds, null, SystemClock.elapsedRealtime() + 600_000)
                    }
                    nextRequestAt.value = SystemClock.elapsedRealtime() + 30_000
                }
            }
        }
        return area?.index
    }
}
