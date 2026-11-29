package com.citymesh.poc.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RelaySchedulerTest {
    private val scheduler = RelayScheduler(Random(1))
    private val params = RelayParams(k = 2, backoffMinMs = 20, backoffMaxMs = 300, jitterMaxMs = 0)

    @Test
    fun `delay is linear between weak and strong`() {
        assertEquals(20L, scheduler.delayMs(-100, params))
        assertEquals(160L, scheduler.delayMs(-70, params))
        assertEquals(300L, scheduler.delayMs(-40, params))
    }

    @Test
    fun `rssi outside the range is clamped`() {
        assertEquals(20L, scheduler.delayMs(-120, params))
        assertEquals(300L, scheduler.delayMs(-10, params))
    }

    @Test
    fun `jitter stays within its maximum`() {
        val withJitter = params.copy(jitterMaxMs = 50)
        repeat(100) { assertTrue(scheduler.delayMs(-100, withJitter) in 20L..70L) }
    }
}
