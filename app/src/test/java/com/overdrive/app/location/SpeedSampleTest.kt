package com.overdrive.app.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedSampleTest {
    @Test
    fun zeroSpeedIsAValidReadingAndMotionConvertsToKilometresPerHour() {
        assertEquals(0, usableSpeedKmh(0f, null, 0L))
        assertEquals(64, usableSpeedKmh(17.8f, 1f, 100L))
    }

    @Test
    fun missingOrUnreliableReadingsNeverLookLikeAStoppedCar() {
        assertNull(usableSpeedKmh(null, null, 0L))
        assertNull(usableSpeedKmh(Float.NaN, null, 0L))
        assertNull(usableSpeedKmh(0f, 4f, 0L))
        assertNull(usableSpeedKmh(0f, 1f, SPEED_FRESHNESS_MILLIS))
    }
}
