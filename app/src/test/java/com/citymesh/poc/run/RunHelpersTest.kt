package com.citymesh.poc.run

import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunHelpersTest {
    @Test
    fun `sntp offset uses the standard formula`() {
        assertEquals(100L, SntpSample(t0 = 0, t1 = 150, t2 = 160, t3 = 110).offsetMs)
        assertEquals(100L, SntpSample(t0 = 0, t1 = 150, t2 = 160, t3 = 110).roundTripMs)
    }

    @Test
    fun `clock sync keeps the fastest sample`() =
        runTest {
            val samples = ArrayDeque(listOf(SntpSample(0, 500, 500, 400), SntpSample(0, 30, 30, 20), null))
            assertEquals(20L, ClockSync { samples.removeFirst() }.measureOffsetMs())
        }

    @Test
    fun `clock sync without answers is unknown`() =
        runTest {
            assertNull(ClockSync { null }.measureOffsetMs())
        }

    @Test
    fun `roster mask sets bit id minus one`() {
        val roster =
            Roster(selfId = 1).apply {
                add(3)
                add(15)
                add(0)
            }
        assertEquals(listOf(1, 3, 15), roster.members)
        assertEquals(0b100_0000_0000_0101, roster.mask)
    }

    @Test
    fun `interval follows rate and stays within jitter`() {
        val traffic = TrafficGenerator(Random(1))
        assertEquals(2_000L, traffic.nextIntervalMs(rateMilliPerSec = 500, rateJitterPct = 0))
        repeat(100) { assertTrue(traffic.nextIntervalMs(500, 20) in 1_600L..2_400L) }
    }
}
