package com.overdrive.app.discord

import android.content.res.Resources
import android.os.SystemClock
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.DriveMode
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

internal enum class DiscordPresenceStatus { Unavailable, Ready, Waiting, Sending, Accepted, ClearRequested, Failed }

/** Only the current session. A callback belongs to the card sent, never to a newer preview. */
internal data class DiscordDelivery(
    val status: DiscordPresenceStatus = DiscordPresenceStatus.Ready,
    val session: Long? = null,
    val pending: DiscordActivityFields? = null,
    val accepted: DiscordActivityFields? = null,
    val acceptedAtMillis: Long? = null,
) {
    fun forDrive(drive: DriveState): DiscordDelivery {
        if (drive.mode == DriveMode.Demo || status == DiscordPresenceStatus.Unavailable) {
            return DiscordDelivery(DiscordPresenceStatus.Unavailable)
        }
        if (!drive.isActive) return DiscordDelivery()
        if (session != drive.startedAtMillis || status == DiscordPresenceStatus.Ready) {
            return DiscordDelivery(DiscordPresenceStatus.Waiting)
        }
        val current = DiscordActivityFields.from(drive)
        return when {
            status == DiscordPresenceStatus.Accepted && accepted != current ||
                status == DiscordPresenceStatus.Sending && pending != current ->
                copy(status = DiscordPresenceStatus.Waiting)
            else -> this
        }
    }
}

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
        if (client == null) DiscordDelivery(DiscordPresenceStatus.Unavailable) else DiscordDelivery(),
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
                    mutableStatus.value = DiscordDelivery()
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
        val session = drive.value.startedAtMillis
        var delivery = DiscordDelivery(DiscordPresenceStatus.Waiting, session)
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val current = drive.value
            if (current.discordPublishStartEpochSeconds != startedAtEpochSeconds) return

            publisher.runCallbacks()
            if (delivery.pending?.hasRevokedField(current) == true || delivery.accepted?.hasRevokedField(current) == true) {
                // Clear the existing card promptly when a field is withdrawn.
                publisher.clear()
                delivery = DiscordDelivery(DiscordPresenceStatus.ClearRequested, session)
            }

            val sent = delivery.pending
            if (sent != null) {
                when (publisher.takeUpdateResult()) {
                    DiscordUpdateResult.Accepted -> {
                        delivery = DiscordDelivery(
                            DiscordPresenceStatus.Accepted, session,
                            accepted = sent, acceptedAtMillis = System.currentTimeMillis(),
                        )
                    }
                    DiscordUpdateResult.Failed -> {
                        nextUpdateAt = now + RETRY_INTERVAL_MS
                        delivery = delivery.copy(status = DiscordPresenceStatus.Failed, pending = null)
                    }
                    DiscordUpdateResult.Pending -> if (now - lastSentAt >= CALLBACK_TIMEOUT_MS) {
                        publisher.clear()
                        nextUpdateAt = now + RETRY_INTERVAL_MS
                        delivery = DiscordDelivery(DiscordPresenceStatus.Failed, session)
                    }
                }
            }

            val fields = DiscordActivityFields.from(current)
            val needsUpdate = fields != delivery.accepted || delivery.status == DiscordPresenceStatus.Failed ||
                now - lastSentAt >= REFRESH_INTERVAL_MS
            if (delivery.pending == null && needsUpdate && now >= nextUpdateAt) {
                delivery = delivery.copy(status = DiscordPresenceStatus.Sending, pending = fields)
                publisher.update(resources.formatDiscordActivity(current))
                lastSentAt = now
                nextUpdateAt = now + UPDATE_INTERVAL_MS
            }
            mutableStatus.value = delivery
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
