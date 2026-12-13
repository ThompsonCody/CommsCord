package com.overdrive.app.discord

import android.content.res.Resources
import com.overdrive.app.R
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.formatDuration

private const val PRESENCE_TEXT_LIMIT_BYTES = 128

internal data class DiscordActivity(
    val name: String,
    val details: String,
    val track: String?,
    val artwork: ArtworkImageRef,
    val startedAtEpochSeconds: Long?,
    val elapsedLabel: String?,
)

/** The requested card, shared by the activity preview and the live Discord publisher. */
internal fun Resources.formatDiscordActivity(drive: DriveState): DiscordActivity = DiscordActivity(
    name = getString(R.string.app_name),
    details = discordDriveDetails(drive.presenceSpeedKmh, drive.presenceMappedLimitKmh, drive.presenceRoadName)
        .limitDiscordText(),
    track = drive.presenceTrack?.let { discordTrack(it).limitDiscordText() },
    artwork = drive.presenceArtwork,
    startedAtEpochSeconds = drive.discordPublishStartEpochSeconds,
    // Discord renders elapsed time from the start timestamp. The preview uses the local monotonic
    // timer for the same drive, so adjusting the device's wall clock does not reset the display.
    elapsedLabel = if (drive.isActive) getString(R.string.elapsed, formatDuration(drive.elapsedSeconds)) else null,
)

private fun Resources.discordDriveDetails(speed: Int?, limit: Int?, roadName: String?): String {
    val details = when {
        speed != null && limit != null -> getString(R.string.driving_speed_and_limit, speed, limit)
        speed != null -> getString(R.string.driving_speed, speed)
        limit != null -> getString(R.string.on_the_road_with_limit, limit)
        roadName != null -> return getString(R.string.driving_on_road, roadName)
        else -> getString(R.string.on_the_road)
    }
    return if (roadName == null) details else getString(R.string.driving_details_with_road, details, roadName)
}

internal fun Resources.discordTrack(track: MusicStatus.Playing): String =
    track.artist?.let { getString(R.string.track_with_artist, it, track.title) } ?: track.title

internal fun String.limitDiscordText(): String {
    val encoded = encodeToByteArray()
    if (encoded.size <= PRESENCE_TEXT_LIMIT_BYTES) return this

    // Walk back to the beginning of a partial UTF-8 character before decoding the prefix.
    var end = PRESENCE_TEXT_LIMIT_BYTES
    while ((encoded[end].toInt() and 0xC0) == 0x80) end--
    return encoded.decodeToString(endIndex = end)
}
