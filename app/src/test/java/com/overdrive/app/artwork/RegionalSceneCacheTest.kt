package com.overdrive.app.artwork

import com.overdrive.app.discord.DiscordActivityFields
import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.PresenceArtwork
import com.overdrive.app.model.SceneKey
import com.overdrive.app.model.SceneStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class RegionalSceneCacheTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun aDriveUsesFallbackUntilTheSceneIsReadyAndUpdatesArtworkWithoutRestarting() = runBlocking {
        withTimeout(5_000) {
            val cache = RegionalSceneCache(temp.newFolder(), "https://artwork.example")
            val track = MusicStatus.Playing("Song", "Artist")
            val drive = MutableStateFlow(DriveState(artwork = PresenceArtwork.RoadScene)
                .start(DriveMode.Live, 1, 10).copy(music = track))
            val firstReady = CompletableDeferred<Unit>()
            val pending = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Unit>()
            val calls = mutableListOf<String>()
            val observer = launch {
                observeRegionalScenes(drive, cache) { key ->
                    calls.add(key.region)
                    if (key.region == "ca-bc-shuswap") firstReady.await()
                    if (key.region == "ca-bc-okanagan") {
                        pending.complete(Unit)
                        try { awaitCancellation() } finally { cancelled.complete(Unit) }
                    }
                    SceneDownload("https://artwork.example/${key.region}.jpg", byteArrayOf(1))
                }
            }
            try {
                drive.update { it.withSpeedUpdate(SpeedUpdate.Reading(50, region = "ca-bc-shuswap")) }
                val firstLoading = drive.first { it.sceneStatus == SceneStatus.Loading }
                assertEquals(ArtworkImageRef.AppIcon, firstLoading.presenceArtwork)
                assertEquals(track, DiscordActivityFields.from(firstLoading).track)
                firstReady.complete(Unit)
                drive.first { it.regionalImage != null }
                drive.update { it.withSpeedUpdate(SpeedUpdate.Reading(75, region = "ca-bc-shuswap")) }
                yield()
                drive.update { it.withSpeedUpdate(SpeedUpdate.Reading(66, region = "ca-bc-okanagan")) }
                pending.await()
                assertEquals(ArtworkImageRef.AppIcon, drive.value.presenceArtwork)
                drive.update { it.withSpeedUpdate(SpeedUpdate.Reading(40, region = "ca-bc-metro-vancouver")).tick(6_001) }
                val arrived = drive.first { it.regionalImage?.discordImage?.contains("metro-vancouver") == true }
                cancelled.await()
                assertEquals(arrived.cachedScene, cache.restore())
                assertEquals(listOf("ca-bc-shuswap", "ca-bc-okanagan", "ca-bc-metro-vancouver"), calls)
                assertEquals(firstLoading.discordPublishStartEpochSeconds, arrived.discordPublishStartEpochSeconds)
                assertEquals(6L, arrived.elapsedSeconds)
                assertEquals(40, DiscordActivityFields.from(arrived).speedKmh)
                assertEquals(track, DiscordActivityFields.from(arrived).track)
            } finally {
                observer.cancelAndJoin()
            }
        }
    }

    @Test
    fun generationFailureLeavesTheIconAndDoesNotFreezeDriveFields() = runBlocking {
        withTimeout(5_000) {
            val cache = RegionalSceneCache(temp.newFolder(), "https://artwork.example")
            val drive = MutableStateFlow(DriveState(artwork = PresenceArtwork.RoadScene).start(DriveMode.Live, 1, 10)
                .withSpeedUpdate(SpeedUpdate.Reading(25, region = "ca-bc-shuswap")))
            val observer = launch { observeRegionalScenes(drive, cache) { throw IOException("test outage") } }
            try {
                drive.first { it.sceneStatus == SceneStatus.Unavailable }
                val track = MusicStatus.Playing("New song", "Artist")
                drive.update {
                    it.withSpeedUpdate(SpeedUpdate.Reading(45, region = "ca-bc-shuswap")).tick(3_001).copy(music = track)
                }
                val current = drive.value
                assertEquals(ArtworkImageRef.AppIcon, current.presenceArtwork)
                assertEquals(45, DiscordActivityFields.from(current).speedKmh)
                assertEquals(track, DiscordActivityFields.from(current).track)
                assertEquals(3L, current.elapsedSeconds)
                assertEquals(10L, current.discordPublishStartEpochSeconds)
                assertNull(cache.restore())
            } finally {
                observer.cancelAndJoin()
            }
        }
    }

    @Test
    fun failedReplacementLeavesThePreviousSceneRestorable() {
        val directory = temp.newFolder()
        val cache = RegionalSceneCache(directory, "https://artwork.example")
        val key = SceneKey("ca-bc-shuswap")
        val download = SceneDownload("https://artwork.example/a.jpg", byteArrayOf(1))
        val current = cache.replace(key, download)
        File(directory, "next.properties").mkdir()
        assertThrows(IOException::class.java) { cache.replace(key.copy(region = "ca-bc-okanagan"), download) }
        assertEquals(current, cache.restore())
        assertEquals(1, directory.listFiles()!!.count { it.extension == "jpg" })
    }

    @Test
    fun replacingRegionRetainsOneJpegAndRestoresTheSamePublishedImage() {
        val directory = temp.newFolder()
        val origin = "https://artwork.example"
        val cache = RegionalSceneCache(directory, origin)
        val key = SceneKey("ca-bc-shuswap")
        val first = cache.replace(key, SceneDownload("$origin/a.jpg", byteArrayOf(1)))
        val other = cache.replace(key.copy(region = "ca-bc-metro-vancouver"), SceneDownload("$origin/b.jpg", byteArrayOf(2)))
        assertFalse(File(requireNotNull(first.image.localPath)).exists())
        File(directory, "interrupted-download.jpg").writeBytes(byteArrayOf(4))
        assertEquals(other, RegionalSceneCache(directory, origin).restore())
        assertEquals(1, directory.listFiles()!!.count { it.extension == "jpg" })
        assertNull(RegionalSceneCache(directory, "https://other.example").restore())
        assertEquals(0, directory.listFiles()!!.size)
    }
}
