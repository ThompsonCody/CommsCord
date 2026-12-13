package com.overdrive.app.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationManager.GPS_PROVIDER
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import com.overdrive.app.maps.AndroidRoadMaps
import com.overdrive.app.maps.LiveRoadLookup
import com.overdrive.app.model.SceneRegionTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transformLatest

sealed interface SpeedUpdate {
    data object WaitingForFix : SpeedUpdate
    data object LocationOff : SpeedUpdate
    data object PermissionRequired : SpeedUpdate
    data object Unavailable : SpeedUpdate
    data class Reading(
        val kmh: Int?,
        val mappedLimitKmh: Int? = null,
        val region: String? = null,
    ) : SpeedUpdate
}

internal data class DriveLocationUpdate(val speed: SpeedUpdate, val roadName: String?)

class AndroidSpeedSource internal constructor(context: Context, private val roadMaps: AndroidRoadMaps) {
    private val appContext = context.applicationContext

    // Collect only during a foreground drive session. Cancelling removes the GPS listener.
    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun updates(lastRegion: String?): Flow<DriveLocationUpdate> = flow {
        coroutineScope { emitAll(observeFixes(LiveRoadLookup(this), lastRegion)) }
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeFixes(liveRoads: LiveRoadLookup, lastRegion: String?): Flow<DriveLocationUpdate> = flow {
        val matchers = mutableMapOf<RoadIndex, RoadLimitMatcher>()
        val road = CurrentRoadTracker()
        emitAll(gpsEvents(lastRegion).transformLatest { event ->
            when (event) {
                is GpsEvent.Status -> {
                    matchers.clear()
                    if (event.update == SpeedUpdate.WaitingForFix) road.forgetCandidate() else road.reset()
                    emitReadings(event.update, road)
                }
                is GpsEvent.Fix -> {
                    val matches = event.position?.let { position ->
                        val indexes = liveRoads.indexFor(position.point)?.let(::listOf)
                            ?: roadMaps.roadIndexes(position.point)
                        val previousRoad = road.current(position.elapsedMillis)?.name
                        matchers.keys.retainAll(indexes.toSet())
                        indexes.associateWith { index ->
                            matchers.getOrPut(index) { RoadLimitMatcher(index) }.update(position, previousRoad)
                        }
                    }
                    val position = event.position
                    if (position != null && event.expiresAtMillis > SystemClock.elapsedRealtime()) {
                        val namedMatches = matches.orEmpty().filterKeys(RoadIndex::hasRoadNames).values
                        val roadName = namedMatches.map { it?.roadName }.distinct().singleOrNull()
                        road.addFix(position, roadName, namedMatches.any { it?.previousRoadPlausible == true })
                    } else {
                        matchers.clear()
                        road.forgetCandidate()
                    }
                    val limit = matches?.values?.map { it?.limitKmh }?.distinct()?.singleOrNull()
                    emitReadings(SpeedUpdate.Reading(event.kmh, limit, event.region), road, event.expiresAtMillis)
                }
            }
        })
    }

    // Speed keeps its existing freshness window. The confirmed road has a longer hold
    // and must still expire if the device stops sending fixes altogether.
    private suspend fun FlowCollector<DriveLocationUpdate>.emitReadings(
        speed: SpeedUpdate,
        road: CurrentRoadTracker,
        speedExpiresAt: Long? = null,
    ) {
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val speedExpiry = speedExpiresAt?.takeIf { it > now }
            val currentSpeed = if (speedExpiresAt == null || speedExpiry != null) speed else SpeedUpdate.WaitingForFix
            val currentRoad = road.current(now)
            emit(DriveLocationUpdate(currentSpeed, currentRoad?.name))
            val nextExpiry = listOfNotNull(speedExpiry, currentRoad?.expiresAtMillis).minOrNull() ?: return
            delay((nextExpiry - SystemClock.elapsedRealtime()).coerceAtLeast(1))
        }
    }

    private fun gpsEvents(lastRegion: String?): Flow<GpsEvent> = callbackFlow {
        if (appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            trySend(GpsEvent.Status(SpeedUpdate.PermissionRequired))
            close()
            return@callbackFlow
        }

        val locationManager = appContext.getSystemService(LocationManager::class.java)
        if (locationManager == null || GPS_PROVIDER !in locationManager.allProviders) {
            trySend(GpsEvent.Status(SpeedUpdate.Unavailable))
            close()
            return@callbackFlow
        }

        val regions = SceneRegionTracker(lastRegion)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // The exact fix stays here. UI state receives metrics, a road label, and a coarse artwork choice.
                val observedAtMillis = location.elapsedRealtimeNanos / 1_000_000
                val ageMillis = SystemClock.elapsedRealtime() - observedAtMillis
                val metersPerSecond = location.speed.takeIf { location.hasSpeed() }
                val speed = usableSpeedKmh(
                    speedMetersPerSecond = metersPerSecond,
                    accuracyMetersPerSecond = location.speedAccuracyMetersPerSecond
                        .takeIf { location.hasSpeedAccuracy() },
                    ageMillis = ageMillis,
                )
                val position = location.roadFix(observedAtMillis)?.takeIf {
                    ageMillis in 0 until SPEED_FRESHNESS_MILLIS
                }
                val region = if (location.hasAccuracy() && location.accuracy in 0f..1_000f &&
                    ageMillis in 0 until SPEED_FRESHNESS_MILLIS
                ) regions.addFix(location.latitude, location.longitude, observedAtMillis) else null
                val event = if (speed == null && position == null && region == null) {
                    GpsEvent.Status(SpeedUpdate.WaitingForFix)
                } else {
                    GpsEvent.Fix(
                        kmh = speed,
                        region = region,
                        position = position,
                        expiresAtMillis = observedAtMillis + SPEED_FRESHNESS_MILLIS,
                    )
                }
                trySend(event)
            }

            override fun onProviderEnabled(provider: String) {
                trySend(GpsEvent.Status(SpeedUpdate.WaitingForFix))
            }

            override fun onProviderDisabled(provider: String) {
                regions.reset()
                trySend(GpsEvent.Status(SpeedUpdate.LocationOff))
            }

            // Android versions before API 30 require this legacy callback to be implemented.
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        try {
            val initialStatus = if (locationManager.isProviderEnabled(GPS_PROVIDER)) {
                SpeedUpdate.WaitingForFix
            } else {
                regions.reset()
                SpeedUpdate.LocationOff
            }
            trySend(GpsEvent.Status(initialStatus))
            locationManager.requestLocationUpdates(
                GPS_PROVIDER,
                UPDATE_INTERVAL_MILLIS,
                0f,
                listener,
                Looper.getMainLooper(),
            )
        } catch (_: SecurityException) {
            trySend(GpsEvent.Status(SpeedUpdate.PermissionRequired))
            close()
            return@callbackFlow
        } catch (_: IllegalArgumentException) {
            trySend(GpsEvent.Status(SpeedUpdate.Unavailable))
            close()
            return@callbackFlow
        }

        awaitClose { locationManager.removeUpdates(listener) }
    }.buffer(Channel.CONFLATED)

    private fun Location.roadFix(elapsedMillis: Long): RoadFix? {
        if (!hasAccuracy() || accuracy.toDouble() !in 0.0..MAX_POSITION_ERROR_METERS) return null
        val heading = bearing.toDouble().takeIf {
            hasBearing() && hasBearingAccuracy() && bearingAccuracyDegrees in 0f..35f && speed >= 3f
        }
        return RoadFix(RoadPoint(latitude, longitude), elapsedMillis, accuracy.toDouble(), heading)
    }

    private sealed interface GpsEvent {
        data class Status(val update: SpeedUpdate) : GpsEvent
        data class Fix(val kmh: Int?, val region: String?, val position: RoadFix?, val expiresAtMillis: Long) : GpsEvent
    }

    private companion object {
        const val UPDATE_INTERVAL_MILLIS = 1_000L
    }
}
