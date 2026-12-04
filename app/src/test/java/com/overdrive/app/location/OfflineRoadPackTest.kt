package com.overdrive.app.location

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineRoadPackTest {
    @Test
    fun packKeepsOneWayDirectionsAndRoadsWithMissingLimits() {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).bufferedWriter().use { writer ->
            writer.appendLine("# Source attribution")
            writer.appendLine("commscord-roads-v1\t50.5\t-119.8\t50.94\t-118.90")
            writer.appendLine("50.7\t-119.301\t50.7\t-119.299\t60\t-1")
            writer.appendLine("50.702\t-119.301\t50.702\t-119.299\t0\t0")
        }
        val index = readRoadPack(bytes.toByteArray().inputStream())
        val oneWay = RoadPoint(50.7, -119.3)
        assertEquals(60, index.mappedLimit(oneWay, 6.0, 90.0))
        assertNull(index.mappedLimit(oneWay, 6.0, 270.0))
        assertNull(index.mappedLimit(RoadPoint(50.702, -119.3), 6.0, 90.0))
    }
}
