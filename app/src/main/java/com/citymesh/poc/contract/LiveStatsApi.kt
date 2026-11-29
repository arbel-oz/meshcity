package com.citymesh.poc.contract

import kotlinx.coroutines.flow.StateFlow

/** Live counters for the Run screen, for the current run. */
data class LiveCounters(
    val sent: Int = 0,
    val uniqueReceived: Int = 0,
    val duplicates: Int = 0,
    val relayed: Int = 0,
    val suppressed: Int = 0,
    val corrupt: Int = 0,
    val advErrors: Int = 0,
    val queueDepth: Int = 0,
)

/** Counters derived from the event stream. Implemented in `metrics/`. */
interface LiveStatsApi {
    /** Current counters. */
    val counters: StateFlow<LiveCounters>
}
