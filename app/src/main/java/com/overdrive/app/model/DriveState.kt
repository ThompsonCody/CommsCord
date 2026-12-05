package com.overdrive.app.model

import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.media.MusicStatus
import java.util.Locale

enum class DriveMode { Live, Demo }

data class DriveState(
    val mode: DriveMode? = null,
    val startedAtMillis: Long? = null,
    val elapsedSeconds: Long = 0,
    val sampleSpeedKmh: Int = 64,
    val gps: SpeedUpdate = SpeedUpdate.WaitingForFix,
    val music: MusicStatus = MusicStatus.Unavailable,
    val shareSpeed: Boolean = true,
    val shareMappedLimit: Boolean = false,
    val shareMusic: Boolean = true,
    val shareToDiscord: Boolean = false,
    val startedAtEpochSeconds: Long? = null,
) {
    val isActive: Boolean get() = mode != null
    val speedKmh: Int?
        get() = when (mode) {
            DriveMode.Live -> (gps as? SpeedUpdate.Reading)?.kmh
            DriveMode.Demo -> sampleSpeedKmh
            null -> null
        }
    val track: MusicStatus.Playing?
        get() = when (mode) {
            DriveMode.Live -> music as? MusicStatus.Playing
            DriveMode.Demo -> MusicStatus.Playing(title = "Very Noise", artist = "Igorrr")
            null -> null
        }
    val mappedLimitKmh: Int?
        get() = when (mode) {
            DriveMode.Live -> (gps as? SpeedUpdate.Reading)?.mappedLimitKmh
            DriveMode.Demo -> 60
            null -> null
        }
    val presenceSpeedKmh: Int? get() = speedKmh?.takeIf { shareSpeed }
    val presenceMappedLimitKmh: Int? get() = mappedLimitKmh?.takeIf { shareMappedLimit }
    val presenceTrack: MusicStatus.Playing? get() = track?.takeIf { shareMusic }
    internal val discordPublishStartEpochSeconds: Long?
        get() = startedAtEpochSeconds?.takeIf { mode == DriveMode.Live && shareToDiscord }

    fun start(mode: DriveMode, nowMillis: Long, nowEpochSeconds: Long? = null): DriveState =
        if (isActive) this else copy(
            mode = mode,
            startedAtMillis = nowMillis,
            elapsedSeconds = 0,
            startedAtEpochSeconds = nowEpochSeconds,
        )

    fun stop(): DriveState = clearLiveInputs().copy(
        mode = null,
        startedAtMillis = null,
        elapsedSeconds = 0,
        shareToDiscord = false,
        startedAtEpochSeconds = null,
    )

    fun clearLiveInputs(): DriveState = copy(gps = SpeedUpdate.WaitingForFix, music = MusicStatus.Unavailable)

    fun tick(nowMillis: Long): DriveState {
        val start = startedAtMillis ?: return this
        return copy(elapsedSeconds = ((nowMillis - start) / 1_000).coerceAtLeast(0))
    }
}

fun formatDuration(seconds: Long): String {
    val safeSeconds = seconds.coerceAtLeast(0)
    return String.format(
        Locale.ROOT,
        "%02d:%02d:%02d",
        safeSeconds / 3_600,
        safeSeconds / 60 % 60,
        safeSeconds % 60,
    )
}
