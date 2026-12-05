package com.overdrive.app.drive

import android.os.SystemClock
import com.overdrive.app.discord.DiscordPresence
import com.overdrive.app.discord.DiscordPresenceStatus
import com.overdrive.app.location.AndroidSpeedSource
import com.overdrive.app.media.AndroidMusicSource
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import kotlinx.coroutines.CoroutineScope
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

internal class DriveSession(
    private val speedSource: AndroidSpeedSource,
    private val musicSource: AndroidMusicSource,
    private val discordPresence: DiscordPresence,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(
        if (discordPresence.status.value == DiscordPresenceStatus.Unavailable) DriveState()
        else DriveState(shareSpeed = false, shareMusic = false),
    )
    val state = mutableState.asStateFlow()
    internal val discordStatus = discordPresence.status
    private var timer: Job? = null
    private val locationPermissionRevision = MutableStateFlow(0)

    fun start(mode: DriveMode) {
        if (state.value.isActive) return
        mutableState.update {
            it.start(mode, SystemClock.elapsedRealtime(), System.currentTimeMillis() / 1_000)
        }
        timer = scope.launch {
            while (isActive) {
                delay(1_000)
                mutableState.update { it.tick(SystemClock.elapsedRealtime()) }
            }
        }
    }

    suspend fun observeActiveDrive() = coroutineScope {
        mutableState.update { it.clearLiveInputs() }
        launch { observeDriveInputs() }
        discordPresence.publishDuringDrive(state)
    }

    // The drive service owns device observation. The timer is also used for demos.
    private suspend fun observeDriveInputs() {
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
                    mutableState.update { if (it.startedAtMillis == session) it.clearLiveInputs() else it }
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

    fun setShareToDiscord(share: Boolean) {
        mutableState.update { it.copy(shareToDiscord = share) }
    }
}
