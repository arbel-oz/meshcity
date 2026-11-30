package com.citymesh.poc.run

import kotlin.random.Random

/** Send intervals of SPEC §7.2: `1000000 / rateMilliPerSec` ms × uniform(1 − j, 1 + j). */
class TrafficGenerator(
    private val random: Random,
) {
    /** The wait before the next DATA send, in ms. */
    fun nextIntervalMs(
        rateMilliPerSec: Int,
        rateJitterPct: Int,
    ): Long {
        require(rateMilliPerSec > 0) { "rate must be positive" }
        val base = 1_000_000.0 / rateMilliPerSec
        val j = rateJitterPct / 100.0
        val factor = if (j > 0) 1 - j + random.nextDouble() * 2 * j else 1.0
        return (base * factor).toLong().coerceAtLeast(0)
    }
}
