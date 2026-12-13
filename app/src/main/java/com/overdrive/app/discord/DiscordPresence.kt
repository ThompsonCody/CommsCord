package com.overdrive.app.discord

import android.content.res.Resources
import android.os.SystemClock
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.DriveState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal enum class DiscordPresenceStatus { Unavailable, Ready, Sending, Accepted, Failed }

internal enum class DiscordUpdateResult { Pending, Accepted, Failed }

internal interface DiscordPresenceClient {
    fun runCallbacks()
    fun update(activity: DiscordActivity)
    fun takeUpdateResult(): DiscordUpdateResult
    fun clear()
}

internal class DiscordPresence(
    private val resources: Resources,
    private val client: DiscordPresenceClient?,
) {
    private val mutableStatus = MutableStateFlow(
        if (client == null) DiscordPresenceStatus.Unavailable else DiscordPresenceStatus.Ready,
    )
    val status = mutableStatus.asStateFlow()

    suspend fun publishDuringDrive(drive: StateFlow<DriveState>) {
        val publisher = client ?: return
        drive.map { it.discordPublishStartEpochSeconds }
            .distinctUntilChanged()
            .collectLatest { start ->
                if (start == null) return@collectLatest
                try {
                    publishSession(publisher, drive, start)
                } finally {
                    publisher.clear()
                    mutableStatus.value = DiscordPresenceStatus.Ready
                    withContext(NonCancellable) {
                        repeat(3) {
                            publisher.runCallbacks()
                            delay(CALLBACK_INTERVAL_MS)
                        }
                    }
                }
            }
    }

    private suspend fun publishSession(
        publisher: DiscordPresenceClient,
        drive: StateFlow<DriveState>,
        startedAtEpochSeconds: Long,
    ) {
        var lastSentAt = 0L
        var nextUpdateAt = 0L
        var pending: DiscordActivityFields? = null
        var accepted: DiscordActivityFields? = null
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val current = drive.value
            if (current.discordPublishStartEpochSeconds != startedAtEpochSeconds) return

            publisher.runCallbacks()
            if (pending?.hasRevokedField(current) == true || accepted?.hasRevokedField(current) == true) {
                // Clear the existing card promptly when a field is withdrawn.
                publisher.clear()
                pending = null
                accepted = null
                mutableStatus.value = DiscordPresenceStatus.Ready
            }

            val sent = pending
            if (sent != null) {
                when (publisher.takeUpdateResult()) {
                    DiscordUpdateResult.Accepted -> {
                        accepted = sent
                        pending = null
                        mutableStatus.value = DiscordPresenceStatus.Accepted
                    }
                    DiscordUpdateResult.Failed -> {
                        pending = null
                        nextUpdateAt = now + RETRY_INTERVAL_MS
                        mutableStatus.value = DiscordPresenceStatus.Failed
                    }
                    DiscordUpdateResult.Pending -> if (now - lastSentAt >= CALLBACK_TIMEOUT_MS) {
                        publisher.clear()
                        accepted = null
                        pending = null
                        nextUpdateAt = now + RETRY_INTERVAL_MS
                        mutableStatus.value = DiscordPresenceStatus.Failed
                    }
                }
            }

            val fields = DiscordActivityFields.from(current)
            val needsUpdate = fields != accepted || mutableStatus.value == DiscordPresenceStatus.Failed ||
                now - lastSentAt >= REFRESH_INTERVAL_MS
            if (pending == null && needsUpdate && now >= nextUpdateAt) {
                mutableStatus.value = DiscordPresenceStatus.Sending
                publisher.update(resources.formatDiscordActivity(current))
                pending = fields
                lastSentAt = now
                nextUpdateAt = now + UPDATE_INTERVAL_MS
            }
            delay(CALLBACK_INTERVAL_MS)
        }
    }

    private companion object {
        const val CALLBACK_INTERVAL_MS = 100L
        const val CALLBACK_TIMEOUT_MS = 12_000L
        const val UPDATE_INTERVAL_MS = 15_000L
        const val REFRESH_INTERVAL_MS = 60_000L
        const val RETRY_INTERVAL_MS = 30_000L
    }
}

internal data class DiscordActivityFields(
    val speedKmh: Int?,
    val mappedLimitKmh: Int?,
    val roadName: String?,
    val track: MusicStatus.Playing?,
    val artwork: String,
) {
    fun hasRevokedField(drive: DriveState): Boolean =
        (speedKmh != null && !drive.shareSpeed) ||
            (mappedLimitKmh != null && !drive.shareMappedLimit) ||
            (roadName != null && drive.presenceRoadName == null) ||
            (track != null && !drive.shareMusic)

    companion object {
        fun from(drive: DriveState) =
            DiscordActivityFields(
                speedKmh = drive.presenceSpeedKmh,
                mappedLimitKmh = drive.presenceMappedLimitKmh,
                roadName = drive.presenceRoadName,
                track = drive.presenceTrack,
                artwork = drive.presenceArtwork.discordImage,
            )
    }
}
