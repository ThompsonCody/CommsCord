package com.overdrive.app.model

import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.media.MusicStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveStateTest {
    @Test
    fun roadSharingExpiresAfterOneLiveDrive() {
        val drive = DriveState(shareRoadName = true, shareMappedLimit = true).start(DriveMode.Live, 1_000)
        val next = drive.stop().start(DriveMode.Live, 3_000)
        assertFalse(next.shareRoadName)
        assertTrue(next.shareMappedLimit)
        assertNull(next.currentRoadName)
    }

    @Test
    fun demoSwitchesNeverOptTheNextDriveIntoSharing() {
        val initial = DriveState(shareSpeed = false, shareMusic = false)
        val demo = initial.startDemo(1_000).copy(shareMappedLimit = true, shareRoadName = true, sampleSpeedKmh = 83)
        assertNull(demo.discordPublishStartEpochSeconds)
        assertEquals(initial, demo.finishDemo(initial))
        val configured = initial.copy(shareRoadName = true, shareMusic = true)
        assertEquals(configured, configured.startDemo(2_000).finishDemo(configured))
    }

    @Test
    fun repeatedStartKeepsTheOriginalSession() {
        val state = DriveState().start(DriveMode.Live, 1_000).tick(6_000).start(DriveMode.Demo, 8_000)
        assertTrue(state.isActive)
        assertEquals(DriveMode.Live, state.mode)
        assertEquals(1_000L, state.startedAtMillis)
        assertEquals(5L, state.elapsedSeconds)
    }

    @Test
    fun stopClearsPresenceAndTimerButKeepsSharingChoices() {
        val stopped = DriveState(shareMusic = false).start(DriveMode.Live, 1_000).tick(6_000)
            .copy(gps = SpeedUpdate.Reading(64), music = MusicStatus.Playing("Song", "Artist")).stop()
        assertFalse(stopped.isActive)
        assertEquals(0L, stopped.elapsedSeconds)
        assertFalse(stopped.shareMusic)
        assertEquals(SpeedUpdate.WaitingForFix, stopped.gps)
        assertEquals(MusicStatus.Unavailable, stopped.music)
        assertEquals(stopped, stopped.tick(20_000))
    }

    @Test
    fun hiddenFieldsAreAbsentFromThePresenceText() {
        val privateState = DriveState(shareSpeed = false, shareMusic = false).start(DriveMode.Demo, 1_000)
        assertEquals(64, privateState.speedKmh)
        assertNull(privateState.presenceSpeedKmh)
        assertNull(privateState.presenceTrack)
    }

    @Test
    fun liveSessionNeverFallsBackToDemoInputs() {
        val live = DriveState().start(DriveMode.Live, 1_000)
        assertNull(live.presenceSpeedKmh)
        assertNull(live.presenceTrack)
        assertNull(live.mappedLimitKmh)
        assertEquals(0, live.copy(gps = SpeedUpdate.Reading(0)).presenceSpeedKmh)
    }

    @Test
    fun mappedLimitIsOptInAndDisappearsWhenTheGpsReadingIsLost() {
        val live = DriveState().start(DriveMode.Live, 1_000).copy(gps = SpeedUpdate.Reading(62, 60))
        assertEquals(60, live.mappedLimitKmh)
        assertNull(live.presenceMappedLimitKmh)
        val sharing = live.copy(shareMappedLimit = true)
        assertEquals(60, sharing.presenceMappedLimitKmh)
        assertNull(sharing.clearLiveInputs().presenceMappedLimitKmh)
        assertNull(sharing.stop().presenceMappedLimitKmh)
    }

    @Test
    fun timerUsesElapsedTimeRatherThanCountingUpdates() {
        val state = DriveState().start(DriveMode.Live, 1_000).tick(26_500)
        assertEquals(25L, state.elapsedSeconds)
        assertEquals(0L, state.tick(0).elapsedSeconds)
    }

    @Test
    fun everyLiveDriveStartsDiscordPublishingUntilItEnds() {
        val startedAt = 1_800_000_000L
        val initial = DriveState(shareSpeed = false, shareMappedLimit = false, shareMusic = false)
        val live = initial.start(DriveMode.Live, 1_000, startedAt)
        assertNull(initial.discordPublishStartEpochSeconds)
        assertEquals(startedAt, live.discordPublishStartEpochSeconds)
        assertNull(initial.start(DriveMode.Demo, 1_000, startedAt).discordPublishStartEpochSeconds)
        assertNull(live.stop().discordPublishStartEpochSeconds)
    }

    @Test
    fun durationFormatsHoursAndClampsInvalidInput() {
        assertEquals("00:00:00", formatDuration(-1))
        assertEquals("00:24:18", formatDuration(1_458))
        assertEquals("01:01:01", formatDuration(3_661))
    }
}
