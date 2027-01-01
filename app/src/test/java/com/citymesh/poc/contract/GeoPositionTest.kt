package com.citymesh.poc.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoPositionTest {
    private val jerusalem = GeoPosition.ofDegrees(31.7780000, 35.2350000, 5)

    @Test
    fun `distance matches known values`() {
        assertEquals(0, jerusalem.distanceM(jerusalem))
        // 0.001 degrees of latitude are 111 m; of longitude 111 m * cos(31.778) = 95 m.
        assertEquals(111, jerusalem.distanceM(GeoPosition.ofDegrees(31.7790000, 35.2350000, 5)))
        assertEquals(95, jerusalem.distanceM(GeoPosition.ofDegrees(31.7780000, 35.2360000, 5)))
    }

    @Test
    fun `distance across the date line is short`() {
        assertEquals(222, GeoPosition(0, 1_799_990_000, 5).distanceM(GeoPosition(0, -1_799_990_000, 5)))
    }

    @Test
    fun `detail of a LOCATION event round trips`() {
        assertEquals("lat=31.7780000;lon=35.2350000;accM=5", jerusalem.describe())
        assertEquals(jerusalem, GeoPosition.parse(jerusalem.describe() + ";ageMs=12"))
        assertNull(GeoPosition.parse("unavailable=no_fix"))
    }
}
