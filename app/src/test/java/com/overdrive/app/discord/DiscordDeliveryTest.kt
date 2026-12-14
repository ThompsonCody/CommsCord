package com.overdrive.app.discord

import com.overdrive.app.discord.DiscordPresenceStatus.*
import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import org.junit.Assert.*
import org.junit.Test

class DiscordDeliveryTest {
    private val live = DriveState(shareRoadName = true)
        .start(DriveMode.Live, 1234, 20)
        .withSpeedUpdate(SpeedUpdate.Reading(50, 60), "Lakeshore Drive")
    private val fields = DiscordActivityFields.from(live)
    private val receipt = DiscordDelivery(Accepted, live.startedAtMillis, accepted = fields, acceptedAtMillis = 42_000L)

    @Test fun acceptanceAppliesOnlyToTheFieldsThatWentOut() {
        assertEquals(Accepted, receipt.forDrive(live.tick(5000)).status)
        val turn = live.withSpeedUpdate(SpeedUpdate.Reading(50, 60), "Main Street")
        val next = receipt.forDrive(turn)
        assertEquals(Waiting, next.status)
        assertEquals(42_000L, next.acceptedAtMillis)
        assertEquals(fields, next.accepted)
        assertEquals(Waiting, receipt.forDrive(live.copy(shareRoadName = false)).status)
        assertEquals(Waiting, receipt.forDrive(live.copy(shareMappedLimit = true)).status)
    }

    @Test fun aNewPreviewDoesNotInheritAnInFlightSend() {
        val sending = DiscordDelivery(Sending, live.startedAtMillis, pending = fields)
        assertEquals(Sending, sending.forDrive(live).status)
        assertEquals(Waiting, sending.forDrive(live.copy(shareSpeed = false)).status)
        assertEquals(Failed, receipt.copy(status = Failed).forDrive(live).status)
        assertEquals(ClearRequested, DiscordDelivery(ClearRequested, live.startedAtMillis).forDrive(live).status)
    }

    @Test fun oldDeliveryCannotBeShownOnANewDriveOrInDemo() {
        val stopped = live.stop()
        assertEquals(DiscordDelivery(), receipt.forDrive(stopped))
        val restarted = stopped.start(DriveMode.Live, 5678, 22)
        assertEquals(DiscordDelivery(Waiting), receipt.forDrive(restarted))
        assertEquals(DiscordDelivery(Unavailable), receipt.forDrive(stopped.startDemo(6789)))
        assertEquals(Unavailable, DiscordDelivery(Unavailable).forDrive(live).status)
    }
}
