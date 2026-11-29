package com.citymesh.poc.run

/**
 * Measures the clock offset at JOIN: [SAMPLES] SNTP requests, keeps the one with the smallest
 * round trip (SPEC §7.3). `corrected = local + offsetMs`.
 */
class ClockSync(
    private val query: suspend () -> SntpSample?,
) {
    /** Returns the offset in ms, or null if every request failed. */
    suspend fun measureOffsetMs(): Long? {
        val samples = List(SAMPLES) { query() }.filterNotNull()
        return samples.minByOrNull { it.roundTripMs }?.offsetMs
    }

    private companion object {
        const val SAMPLES = 3
    }
}
