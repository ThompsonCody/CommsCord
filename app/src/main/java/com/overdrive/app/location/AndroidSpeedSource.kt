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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest

sealed interface SpeedUpdate {
    data object WaitingForFix : SpeedUpdate
    data object LocationOff : SpeedUpdate
    data object PermissionRequired : SpeedUpdate
    data object Unavailable : SpeedUpdate
    data class Reading(val kmh: Int) : SpeedUpdate
}

class AndroidSpeedSource(context: Context) {
    private val appContext = context.applicationContext

    // Collect only during a foreground drive session. Cancelling removes the GPS listener.
    @OptIn(ExperimentalCoroutinesApi::class)
    fun updates(): Flow<SpeedUpdate> = gpsEvents()
        .transformLatest { event ->
            val expiresAt = event.expiresAtMillis
            if (expiresAt == null) {
                emit(event.update)
            } else {
                val remainingMillis = expiresAt - SystemClock.elapsedRealtime()
                if (remainingMillis > 0) {
                    emit(event.update)
                    delay(remainingMillis)
                }
                emit(SpeedUpdate.WaitingForFix)
            }
        }
        .distinctUntilChanged()

    private fun gpsEvents(): Flow<GpsEvent> = callbackFlow {
        if (appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            trySend(GpsEvent(SpeedUpdate.PermissionRequired))
            close()
            return@callbackFlow
        }

        val locationManager = appContext.getSystemService(LocationManager::class.java)
        if (locationManager == null || GPS_PROVIDER !in locationManager.allProviders) {
            trySend(GpsEvent(SpeedUpdate.Unavailable))
            close()
            return@callbackFlow
        }

        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                // Keep the raw location inside this callback. Only speed leaves the adapter.
                val observedAtMillis = location.elapsedRealtimeNanos / 1_000_000
                val speed = usableSpeedKmh(
                    speedMetersPerSecond = location.speed.takeIf { location.hasSpeed() },
                    accuracyMetersPerSecond = location.speedAccuracyMetersPerSecond
                        .takeIf { location.hasSpeedAccuracy() },
                    ageMillis = SystemClock.elapsedRealtime() - observedAtMillis,
                )
                val event = if (speed == null) {
                    GpsEvent(SpeedUpdate.WaitingForFix)
                } else {
                    GpsEvent(SpeedUpdate.Reading(speed), observedAtMillis + SPEED_FRESHNESS_MILLIS)
                }
                trySend(event)
            }

            override fun onProviderEnabled(provider: String) {
                trySend(GpsEvent(SpeedUpdate.WaitingForFix))
            }

            override fun onProviderDisabled(provider: String) {
                trySend(GpsEvent(SpeedUpdate.LocationOff))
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
            trySend(GpsEvent(initialStatus))
            locationManager.requestLocationUpdates(
                GPS_PROVIDER,
                UPDATE_INTERVAL_MILLIS,
                0f,
                listener,
                Looper.getMainLooper(),
            )
        } catch (_: SecurityException) {
            trySend(GpsEvent(SpeedUpdate.PermissionRequired))
            close()
            return@callbackFlow
        } catch (_: IllegalArgumentException) {
            trySend(GpsEvent(SpeedUpdate.Unavailable))
            close()
            return@callbackFlow
        }

        awaitClose { locationManager.removeUpdates(listener) }
    }.buffer(Channel.CONFLATED)

    private data class GpsEvent(val update: SpeedUpdate, val expiresAtMillis: Long? = null)

    private companion object {
        const val UPDATE_INTERVAL_MILLIS = 1_000L
    }
}
