package com.overdrive.app.drive

import android.os.SystemClock
import com.overdrive.app.artwork.ArtworkClient
import com.overdrive.app.artwork.ArtworkStore
import com.overdrive.app.artwork.observeRegionalScenes
import com.overdrive.app.discord.DiscordPresence
import com.overdrive.app.discord.DiscordPresenceStatus
import com.overdrive.app.location.AndroidSpeedSource
import com.overdrive.app.media.AndroidMusicSource
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.PresenceArtwork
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
    private val artworkStore: ArtworkStore,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(
        artworkStore.restore().let { initial ->
            if (discordPresence.status.value.status == DiscordPresenceStatus.Unavailable) initial
            else initial.copy(shareSpeed = false, shareMusic = false)
        },
    )
    val state = mutableState.asStateFlow()
    internal val discordStatus = discordPresence.status
    private var timer: Job? = null
    private var beforeDemo: DriveState? = null
    private val locationPermissionRevision = MutableStateFlow(0)

    fun start(mode: DriveMode) {
        if (state.value.isActive) return
        val initial = state.value
        mutableState.value = if (mode == DriveMode.Demo) {
            beforeDemo = initial
            initial.startDemo(SystemClock.elapsedRealtime())
        } else {
            initial.start(mode, SystemClock.elapsedRealtime(), System.currentTimeMillis() / 1_000)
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
        artworkStore.server?.let { server ->
            val client = ArtworkClient(server)
            launch { observeRegionalScenes(mutableState, artworkStore.regionalCache, client::regionalScene) }
        }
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
                                speedSource.updates(state.value.region).collect { update ->
                                    mutableState.update {
                                        if (it.startedAtMillis == session) it.withSpeedUpdate(update.speed, update.roadName) else it
                                    }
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
        val previous = beforeDemo
        mutableState.update { if (previous != null) it.finishDemo(previous) else it.stop() }
        beforeDemo = null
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

    fun setShareRoadName(share: Boolean) {
        mutableState.update { it.copy(shareRoadName = share) }
    }

    fun setShareMusic(share: Boolean) {
        mutableState.update { it.copy(shareMusic = share) }
    }

    fun chooseArtwork(artwork: PresenceArtwork, automaticRoad: Boolean = false) {
        val current = state.value
        if (artwork == PresenceArtwork.MyCar && current.carArtwork == null) return
        selectArtwork(current.copy(
            artwork = artwork,
            useRegionalRoad = if (artwork == PresenceArtwork.RoadScene) automaticRoad else current.useRegionalRoad,
        ))
    }

    fun chooseHostedArtwork(artwork: PresenceArtwork, image: ArtworkImageRef) {
        val current = state.value
        val selected = when (artwork) {
            PresenceArtwork.CommsCord -> return
            PresenceArtwork.RoadScene -> current.copy(artwork = artwork, generatedRoadArtwork = image, useRegionalRoad = false)
            PresenceArtwork.MyCar -> current.copy(artwork = artwork, carArtwork = image)
        }
        selectArtwork(selected)
    }

    private fun selectArtwork(selected: DriveState) {
        if (selected == state.value) return
        artworkStore.saveSelection(selected)
        mutableState.value = selected
    }
}
