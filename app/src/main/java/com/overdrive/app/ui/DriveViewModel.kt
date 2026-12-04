package com.overdrive.app.ui

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.overdrive.app.location.AndroidSpeedSource
import com.overdrive.app.media.AndroidMusicSource
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DriveViewModel(
    private val speedSource: AndroidSpeedSource,
    private val musicSource: AndroidMusicSource,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DriveState())
    val state = mutableState.asStateFlow()
    private var timer: Job? = null
    private val locationPermissionRevision = MutableStateFlow(0)

    fun start(mode: DriveMode) {
        if (state.value.isActive) return
        mutableState.update { it.start(mode, SystemClock.elapsedRealtime()) }
        timer = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                mutableState.update { it.tick(SystemClock.elapsedRealtime()) }
            }
        }
    }

    // The activity calls this only while visible. The timer is independent of the device inputs.
    suspend fun observeDriveInputs() {
        state.map { if (it.mode == DriveMode.Live) it.startedAtMillis else null }
            .distinctUntilChanged()
            .collectLatest { session ->
                if (session == null) return@collectLatest
                try {
                    coroutineScope {
                        launch {
                            locationPermissionRevision.collectLatest {
                                speedSource.updates().collect { update ->
                                    mutableState.update { if (it.startedAtMillis == session) it.copy(gps = update) else it }
                                }
                            }
                        }
                        launch {
                            musicSource.observe().collect { update ->
                                mutableState.update { if (it.startedAtMillis == session) it.copy(music = update) else it }
                            }
                        }
                    }
                } finally {
                    mutableState.update { it.clearLiveInputs() }
                }
            }
    }

    fun refreshLocationPermission() {
        locationPermissionRevision.update { it + 1 }
    }

    fun stop() {
        timer?.cancel()
        timer = null
        mutableState.update { it.stop() }
    }

    fun setSpeed(speed: Int) {
        mutableState.update { it.copy(sampleSpeedKmh = speed.coerceIn(0, 120)) }
    }

    fun setShareSpeed(share: Boolean) {
        mutableState.update { it.copy(shareSpeed = share) }
    }

    fun setShareMappedLimit(share: Boolean) {
        mutableState.update { it.copy(shareMappedLimit = share) }
    }

    fun setShareMusic(share: Boolean) {
        mutableState.update { it.copy(shareMusic = share) }
    }
}
