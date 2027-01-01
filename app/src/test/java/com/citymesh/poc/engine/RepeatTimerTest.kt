package com.citymesh.poc.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatTimerTest {
    @Test
    fun `first wait depends on the burst length`() {
        assertEquals(3_000, RepeatTimer(burstMs = 1_000).waitMs())
    }

    @Test
    fun `samples follow RFC 6298`() {
        val timer = RepeatTimer(burstMs = 500)
        timer.addSample(1_000) // average 1000, deviation 500
        assertEquals(3_000, timer.waitMs())
        timer.addSample(2_000) // deviation 0.75 * 500 + 0.25 * 1000 = 625, average 1125
        assertEquals(3_625, timer.waitMs())
    }

    @Test
    fun `slower repeats make the wait longer`() {
        val timer = RepeatTimer(burstMs = 500)
        repeat(20) { timer.addSample(300) }
        assertEquals(800, timer.waitMs()) // the lower limit, 500 + 300
        repeat(5) { timer.addSample(3_000) }
        assertTrue(timer.waitMs() > 3_000)
    }

    @Test
    fun `wait doubles after every resend up to the limit and recovers with a sample`() {
        val timer = RepeatTimer(burstMs = 500)
        timer.backOff()
        assertEquals(4_000, timer.waitMs())
        timer.backOff()
        assertEquals(8_000, timer.waitMs())
        repeat(100) { timer.backOff() }
        assertEquals(10_000, timer.waitMs())
        timer.addSample(400)
        assertEquals(1_200, timer.waitMs())
    }

    @Test
    fun `longest burst still gets a wait after its end`() {
        assertEquals(10_300, RepeatTimer(burstMs = 10_000).waitMs())
    }
}
