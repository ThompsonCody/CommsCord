package com.overdrive.app

import com.overdrive.app.artwork.ArtworkServer
import com.overdrive.app.discord.DiscordActivityFields
import com.overdrive.app.discord.limitDiscordText
import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.CachedScene
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.PresenceArtwork
import com.overdrive.app.model.RegionalPhoto
import com.overdrive.app.model.SceneKey
import com.overdrive.app.model.SceneRegionTracker
import com.overdrive.app.model.SceneRegions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordActivityTest {
    @Test
    fun roadSharingIsOptionalAndItsRevocationLeavesOtherFieldsAndTheDriveIntact() {
        val drive = DriveState(shareMappedLimit = true).start(DriveMode.Live, 5_000, 10)
            .withSpeedUpdate(SpeedUpdate.Reading(48, 50), roadName = "Lakeshore Drive")
            .copy(music = MusicStatus.Playing("Song", "Artist"))
        val privateFields = DiscordActivityFields.from(drive)
        assertEquals("Lakeshore Drive", drive.currentRoadName)
        assertNull(privateFields.roadName)

        val sharing = drive.copy(shareRoadName = true)
        val published = DiscordActivityFields.from(sharing)
        assertEquals(privateFields.copy(roadName = "Lakeshore Drive"), published)
        val turn = sharing.withSpeedUpdate(SpeedUpdate.Reading(48, 50), roadName = "Main Street")
        assertEquals(published.copy(roadName = "Main Street"), DiscordActivityFields.from(turn))
        assertFalse(published.hasRevokedField(turn))
        assertTrue(published.hasRevokedField(drive))
        assertTrue(published.hasRevokedField(sharing.withSpeedUpdate(SpeedUpdate.WaitingForFix)))
        assertEquals(sharing.startedAtEpochSeconds, turn.startedAtEpochSeconds)
        assertNull(sharing.stop().currentRoadName)
    }

    @Test
    fun clipsTextAtACompleteUtf8Character() {
        assertEquals("a".repeat(128), "a".repeat(130).limitDiscordText())
        assertEquals("a".repeat(124) + "🎵", ("a".repeat(124) + "🎵x").limitDiscordText())
        assertEquals("a".repeat(126), ("a".repeat(126) + "🎵").limitDiscordText())
    }

    @Test
    fun changingOnlyArtworkQueuesAnUpdatedCardWithoutRevokingFields() {
        val drive = DriveState(shareMappedLimit = true).start(DriveMode.Live, 5_000, 10)
            .copy(gps = SpeedUpdate.Reading(48, 50), music = MusicStatus.Playing("Song", "Artist"))
        val original = DiscordActivityFields.from(drive)
        val key = SceneKey("cell-141-179")
        val scene = ArtworkImageRef("https://artwork.example/artwork/shuswap.jpg", R.string.artwork_road_scene)
        val changed = drive.copy(artwork = PresenceArtwork.RoadScene, region = key.region, cachedScene = CachedScene(key, scene))
        val update = DiscordActivityFields.from(changed)

        assertNotEquals(original, update)
        assertEquals(original.copy(artwork = scene.discordImage), update)
        assertFalse(original.hasRevokedField(changed))
        assertEquals(drive.discordPublishStartEpochSeconds, changed.discordPublishStartEpochSeconds)
    }

    @Test
    fun artworkPreferenceRestoresSavedChoiceAndFallsBackToIcon() {
        val saved = PresenceArtwork.RoadScene.preferenceId
        assertEquals(PresenceArtwork.RoadScene, PresenceArtwork.fromPreference(saved))
        assertEquals(PresenceArtwork.CommsCord, PresenceArtwork.fromPreference("unknown"))
        assertEquals(PresenceArtwork.CommsCord, PresenceArtwork.fromPreference(null))
    }

    @Test
    fun automaticArtworkFollowsTheConfirmedRegionAndReusesTheLocalScene() {
        val drive = DriveState(artwork = PresenceArtwork.RoadScene).start(DriveMode.Live, 100)
        val withoutFix = drive.withSpeedUpdate(SpeedUpdate.Reading(64))
        assertNull(withoutFix.sceneKey)
        val shuswap = SceneRegions.resolve(50.69, -119.28)
        val vancouver = SceneRegions.resolve(49.24, -123.11, shuswap)
        assertEquals("ca-bc-shuswap", shuswap)
        assertEquals(shuswap, SceneRegions.resolve(50.96, -119.17, shuswap))
        assertEquals("ca-bc-metro-vancouver", vancouver)
        assertEquals(vancouver, SceneRegions.resolve(49.25, -122.41, vancouver))
        val fixed = drive.withSpeedUpdate(SpeedUpdate.Reading(64, region = shuswap))
        val key = requireNotNull(fixed.sceneKey)
        assertEquals(key, fixed.copy(startedAtEpochSeconds = 101).sceneKey)
        val image = requireNotNull(RegionalPhoto.forRegion(shuswap)).image
        val ready = fixed
        assertNull(ready.hostedSceneKey)
        assertEquals(key, ready.withSpeedUpdate(SpeedUpdate.Reading(30, region = shuswap)).sceneKey)
        assertEquals(image, ready.clearLiveInputs().presenceArtwork)
        val moved = ready.withSpeedUpdate(SpeedUpdate.Reading(64, region = vancouver))
        assertEquals(vancouver, moved.sceneKey?.region)
        assertEquals(RegionalPhoto.forRegion(vancouver)?.image, moved.presenceArtwork)
        assertNotEquals(image, moved.presenceArtwork)
        assertEquals(ArtworkImageRef.AppIcon, moved.withSpeedUpdate(SpeedUpdate.Reading(64, region = "cell-141-179")).presenceArtwork)
        val restarted = ready.stop().start(DriveMode.Live, 200, 500)
        assertNull(restarted.sceneKey)
        assertEquals(ArtworkImageRef.AppIcon, restarted.presenceArtwork)
        assertEquals(key, restarted.withSpeedUpdate(SpeedUpdate.Reading(64, region = shuswap)).sceneKey)
        assertEquals(image, restarted.withSpeedUpdate(SpeedUpdate.Reading(64, region = shuswap)).presenceArtwork)
        assertNull(ready.copy(artwork = PresenceArtwork.MyCar).sceneKey)
        assertNull(ready.copy(mode = DriveMode.Demo).sceneKey)
        assertNull(ready.withSpeedUpdate(SpeedUpdate.PermissionRequired).sceneKey)
        assertNull(ready.withSpeedUpdate(SpeedUpdate.Unavailable).sceneKey)
    }

    @Test
    fun regionTrackerAbsorbsBoundaryDriftAndRequiresRepeatedFreshFixesForACrossing() {
        val tracker = SceneRegionTracker()
        val shuswap = "ca-bc-shuswap"
        assertNull(tracker.addFix(Double.NaN, -119.28, 0))
        assertEquals(shuswap, tracker.addFix(50.69, -119.28, 1_000))
        assertEquals(shuswap, tracker.addFix(50.70, -119.83, 2_000)) // Near the western edge.
        assertEquals(shuswap, tracker.addFix(50.70, -119.91, 3_000)) // Isolated jump.
        assertEquals(shuswap, tracker.addFix(50.70, -119.81, 4_000))
        assertEquals(shuswap, tracker.addFix(50.70, -119.91, 5_000))
        assertEquals(shuswap, tracker.addFix(50.70, -119.92, 7_000))
        assertEquals(shuswap, tracker.addFix(50.70, -119.93, 7_000)) // Duplicate timestamp.
        assertEquals(shuswap, tracker.addFix(50.70, -119.94, 9_000)) // Three fixes, under five seconds.
        assertEquals("ca-bc-kamloops", tracker.addFix(50.70, -119.95, 10_000))
        assertEquals("ca-bc-kamloops", tracker.addFix(50.70, -119.81, 11_000))
        assertEquals("cell-141-179", SceneRegions.resolve(51.50, -0.12))
    }

    @Test
    fun savedArtworkIgnoresGpsAndAReplacementUpdatesTheSameMode() {
        val old = ArtworkImageRef("https://artwork.example/artwork/first.jpg", R.string.artwork_custom_title)
        val new = old.copy(discordImage = "https://artwork.example/artwork/second.jpg")
        val drive = DriveState(artwork = PresenceArtwork.RoadScene, generatedRoadArtwork = old, useRegionalRoad = false)
            .start(DriveMode.Live, 100)
        val original = DiscordActivityFields.from(drive)
        val fixed = drive.withSpeedUpdate(SpeedUpdate.Reading(null, region = "ca-bc-shuswap"))

        assertEquals(original, DiscordActivityFields.from(fixed))
        assertEquals(original.copy(artwork = new.discordImage), DiscordActivityFields.from(fixed.copy(generatedRoadArtwork = new)))
        assertNull(fixed.sceneKey)
        assertEquals(RegionalPhoto.forRegion("ca-bc-shuswap")?.image, fixed.copy(useRegionalRoad = true).presenceArtwork)
        assertEquals(new, fixed.copy(artwork = PresenceArtwork.MyCar, carArtwork = new).presenceArtwork)
        assertEquals(ArtworkImageRef.AppIcon, fixed.copy(artwork = PresenceArtwork.MyCar).presenceArtwork)
    }

    @Test
    fun artworkServiceAndHostedImagesRequireSafeOrigins() {
        assertEquals("https://artwork.example", ArtworkServer.parse("https://artwork.example/")?.origin)
        assertNull(ArtworkServer.parse("https://user@artwork.example"))
        assertNull(ArtworkServer.parse("https://artwork.example?key=leak"))
        assertNull(ArtworkServer.parse("http://artwork.example"))
        assertTrue(ArtworkImageRef.isHostedUrl("https://artwork.example/artwork/scene.jpg"))
        assertFalse(ArtworkImageRef.isHostedUrl("http://artwork.example/artwork/scene.jpg"))
        assertFalse(ArtworkImageRef.isHostedUrl("https://artwork.example/#image"))
    }
}
