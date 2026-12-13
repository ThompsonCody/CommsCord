package com.overdrive.app.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadMapDownloadRulesTest {
    @Test
    fun streetNameTakesPriorityOverRouteNumberAndCanBeStoredInAPackRow() {
        assertEquals("Chemin des Érables", nameForRoadTags(mapOf("name" to " Chemin des\tÉrables\n", "ref" to "QC 132")))
        assertEquals("BC 1", nameForRoadTags(mapOf("name" to "  ", "ref" to "BC 1;BC 97")))
        assertNull(nameForRoadTags(mapOf("maxspeed" to "60")))
    }

    @Test
    fun explicitDirectionalLimitsAndOneWayTagsAreRetained() {
        assertEquals(DirectionalLimits(80, 50), limitsForTags(mapOf("maxspeed" to "50", "maxspeed:forward" to "50 mph")))
        assertEquals(DirectionalLimits(-1, 55), limitsForTags(mapOf("oneway" to "-1", "maxspeed" to "55 km/h")))
        assertEquals(DirectionalLimits(100, -1), limitsForTags(mapOf("highway" to "motorway", "maxspeed" to "100")))
    }

    @Test
    fun uncertainLimitsLeaveTheRoadAvailableAsAnUnknownCandidate() {
        assertEquals(DirectionalLimits(0, 0), limitsForTags(mapOf("maxspeed" to "none")))
        assertEquals(DirectionalLimits(0, 0), limitsForTags(mapOf("maxspeed" to "50", "maxspeed:conditional" to "30 @ (school hours)")))
        assertEquals(DirectionalLimits(0, 0), limitsForTags(mapOf("maxspeed" to "50", "maxspeed:lanes:forward" to "50|70")))
    }

    @Test
    fun aDownloadKeepsBoundaryCrossingsAndIgnoresSegmentsEntirelyOutside() {
        val bounds = DownloadBounds(50.0, -120.0, 50.2, -119.8)
        val edge = bounds.clip(DownloadPoint(50.1, -120.01), DownloadPoint(50.1, -119.79))
        assertNotNull(edge)
        requireNotNull(edge)
        assertEquals(-120.0, edge.first.longitude, 1e-8)
        assertEquals(-119.8, edge.second.longitude, 1e-8)
        assertNull(bounds.clip(DownloadPoint(50.21, -119.95), DownloadPoint(50.22, -119.81)))
    }

    @Test
    fun areasAtTheDateLineStayWithinOneValidQueryRectangle() {
        val east = DownloadBounds.centeredAt(50.0, 179.9999, 20)
        val west = DownloadBounds.centeredAt(50.0, -179.9999, 20)
        assertTrue(east.west < 179.9999 && east.east == 180.0)
        assertTrue(west.east > -179.9999 && west.west == -180.0)
        assertEquals(east.east - east.west, west.east - west.west, 1e-5)
    }
}
