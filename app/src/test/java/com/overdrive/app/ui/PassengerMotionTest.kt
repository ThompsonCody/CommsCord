package com.overdrive.app.ui

import com.overdrive.app.ui.PassengerMotion.COLUMNS
import com.overdrive.app.ui.PassengerMotion.ROWS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassengerMotionTest {
    @Test fun streetlightsWrapInBothDirectionsDuringLongSessions() {
        assertEquals(2879f, PassengerMotion.wrap(-1.0, 2880), 0f)
        assertEquals(0f, PassengerMotion.wrap(-2880.0, 2880), 0f)
        assertEquals(172.5f, PassengerMotion.wrap(2880.0 * 12000 + 172.5, 2880), 0f)
    }

    @Test fun nodDipsAndReturnsOnTheWebsiteBeat() {
        assertEquals(0, PassengerMotion.poseAt(0.0))
        assertEquals(12, PassengerMotion.poseAt(.333))
        assertEquals(0, PassengerMotion.poseAt(.78))
        assertTrue(PassengerMotion.poseAt(1.9) in 8..10)
        assertEquals(0, PassengerMotion.poseAt(3.125))
    }

    @Test fun driverMovesWithoutShiftingTheCollarOrFoldingTheMesh() {
        val rest = PassengerMotion.poseVertices(0)
        val stride = 2 * (COLUMNS + 1)
        for (step in 1..PassengerMotion.STEPS) {
            val pose = PassengerMotion.poseVertices(step)
            for (row in 0..ROWS) for (column in 0..COLUMNS) {
                val index = row * stride + 2 * column
                if (column == 0 || column == COLUMNS || row == ROWS || rest[index + 1] >= 493f) {
                    assertEquals(rest[index], pose[index], 0f)
                    assertEquals(rest[index + 1], pose[index + 1], 0f)
                }
                if (column < COLUMNS) assertTrue(pose[index] < pose[index + 2])
                if (row < ROWS) assertTrue(pose[index + 1] < pose[index + stride + 1])
            }
            val forehead = stride * 10 + 2 * 18
            assertTrue(pose[forehead] > rest[forehead])
            assertTrue(pose[forehead + 1] > rest[forehead + 1])
        }
    }
}
