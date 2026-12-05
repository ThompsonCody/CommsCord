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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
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
    data class Reading(val kmh: Int?, val mappedLimitKmh: Int? = null) : SpeedUpdate
}

class AndroidSpeedSource internal constructor(context: Context, private val roadMaps: AndroidRoadMaps) {
    private val appContext = context.applicationContext

    // Collect only during a foreground drive session. Cancelling removes the GPS listener.
    @OptIn(ExperimentalCoroutinesApi::class)
    fun updates(): Flow<SpeedUpdate> = flow {
        coroutineScope { emitAll(observeFixes(LiveRoadLookup(this))) }
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeFixes(liveRoads: LiveRoadLookup): Flow<SpeedUpdate> = flow {
        val matchers = mutableMapOf<RoadIndex, RoadLimitMatcher>()
        emitAll(gpsEvents().transformLatest { event ->
            when (event) {
                is GpsEvent.Status -> {
                    matchers.clear()
                    emit(event.update)
                }
                is GpsEvent.Fix -> {
                    val limit = event.position?.let { position ->
                        val indexes = liveRoads.indexFor(position.point)?.let(::listOf)
                            ?: roadMaps.roadIndexes(position.point)
                        matchers.keys.retainAll(indexes.toSet())
                        indexes.map { index -> matchers.getOrPut(index) { RoadLimitMatcher(index) }.update(position) }
                            .distinct().singleOrNull()
                    }
                    if (event.position == null) matchers.clear()

                    val remainingMillis = event.expiresAtMillis - SystemClock.elapsedRealtime()
                    if (remainingMillis > 0) {
                        emit(SpeedUpdate.Reading(event.kmh, limit))
                        delay(remainingMillis)
                    }
                    matchers.clear()
                    emit(SpeedUpdate.WaitingForFix)
                }
            }
        })
    }

    private fun gpsEvents(): Flow<GpsEvent> = callbackFlow {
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

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // The fix stays inside this adapter. UI state receives speed and the mapped limit.
                val observedAtMillis = location.elapsedRealtimeNanos / 1_000_000
                val metersPerSecond = location.speed.takeIf { location.hasSpeed() }
                val speed = usableSpeedKmh(
                    speedMetersPerSecond = metersPerSecond,
                    accuracyMetersPerSecond = location.speedAccuracyMetersPerSecond
                        .takeIf { location.hasSpeedAccuracy() },
                    ageMillis = SystemClock.elapsedRealtime() - observedAtMillis,
                )
                val position = location.roadFix(observedAtMillis)?.takeIf {
                    SystemClock.elapsedRealtime() - observedAtMillis in 0 until SPEED_FRESHNESS_MILLIS
                }
                val event = if (speed == null && position == null) {
                    GpsEvent.Status(SpeedUpdate.WaitingForFix)
                } else {
                    GpsEvent.Fix(
                        kmh = speed,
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
        data class Fix(val kmh: Int?, val position: RoadFix?, val expiresAtMillis: Long) : GpsEvent
    }

    private companion object {
        const val UPDATE_INTERVAL_MILLIS = 1_000L
    }
}
