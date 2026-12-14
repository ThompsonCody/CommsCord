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
    val startedAtEpochSeconds: Long? = null,
    val artwork: PresenceArtwork = PresenceArtwork.CommsCord,
    val generatedRoadArtwork: ArtworkImageRef? = null,
    val carArtwork: ArtworkImageRef? = null,
    val useRegionalRoad: Boolean = true,
    val region: String? = null,
    val cachedScene: CachedScene? = null,
    val sceneStatus: SceneStatus = SceneStatus.Idle,
    val shareRoadName: Boolean = false,
    private val liveRoadName: String? = null,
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
    val currentRoadName: String?
        get() = when (mode) {
            DriveMode.Live -> liveRoadName
            DriveMode.Demo -> "Lakeshore Drive"
            null -> null
        }
    val presenceRoadName: String? get() = currentRoadName?.takeIf { shareRoadName }
    val presenceTrack: MusicStatus.Playing? get() = track?.takeIf { shareMusic }
    internal val sceneKey: SceneKey?
        get() {
            val area = region ?: return null
            if (mode != DriveMode.Live || artwork != PresenceArtwork.RoadScene || !useRegionalRoad) return null
            return SceneKey(area)
        }
    internal val regionalImage: ArtworkImageRef?
        get() = RegionalPhoto.forRegion(region)?.image
            ?: cachedScene?.takeIf { mode == null || region == it.key.region }?.image
    internal val hostedSceneKey: SceneKey?
        get() = sceneKey?.takeUnless { RegionalPhoto.forRegion(it.region) != null }
    internal val presenceArtwork: ArtworkImageRef get() = artworkFor(artwork) ?: ArtworkImageRef.AppIcon
    internal val discordPublishStartEpochSeconds: Long?
        get() = startedAtEpochSeconds?.takeIf { mode == DriveMode.Live }

    internal fun artworkFor(choice: PresenceArtwork): ArtworkImageRef? = when (choice) {
        PresenceArtwork.CommsCord -> ArtworkImageRef.AppIcon
        PresenceArtwork.RoadScene -> (if (useRegionalRoad) regionalImage else generatedRoadArtwork) ?: ArtworkImageRef.AppIcon
        PresenceArtwork.MyCar -> carArtwork
    }

    internal fun withSpeedUpdate(update: SpeedUpdate, roadName: String? = null): DriveState = copy(
        gps = update,
        liveRoadName = roadName,
        region = when {
            mode != DriveMode.Live || update == SpeedUpdate.PermissionRequired ||
                update == SpeedUpdate.LocationOff || update == SpeedUpdate.Unavailable -> null
            update is SpeedUpdate.Reading -> update.region ?: region
            else -> region
        },
    )

    fun start(mode: DriveMode, nowMillis: Long, nowEpochSeconds: Long? = null): DriveState =
        if (isActive) this else copy(
            mode = mode,
            startedAtMillis = nowMillis,
            elapsedSeconds = 0,
            startedAtEpochSeconds = nowEpochSeconds,
        )

    fun stop(): DriveState = clearLiveInputs().copy(
        mode = null,
        shareRoadName = false,
        startedAtMillis = null,
        elapsedSeconds = 0,
        startedAtEpochSeconds = null,
        region = null,
        sceneStatus = SceneStatus.Idle,
    )

    /** A demo gets its own switches, even when the next real drive has already been configured. */
    internal fun startDemo(nowMillis: Long): DriveState = if (isActive) this else
        start(DriveMode.Demo, nowMillis).copy(
            shareSpeed = true, shareMappedLimit = false, shareMusic = true, shareRoadName = false,
        )

    internal fun finishDemo(previous: DriveState): DriveState = stop().copy(
        shareSpeed = previous.shareSpeed,
        shareMusic = previous.shareMusic,
        shareMappedLimit = previous.shareMappedLimit,
        shareRoadName = previous.shareRoadName,
        sampleSpeedKmh = previous.sampleSpeedKmh,
    )

    fun clearLiveInputs(): DriveState = copy(
        gps = SpeedUpdate.WaitingForFix,
        music = MusicStatus.Unavailable,
        liveRoadName = null,
    )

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
