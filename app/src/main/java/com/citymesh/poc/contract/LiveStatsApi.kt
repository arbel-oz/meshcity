package com.citymesh.poc.contract

import kotlinx.coroutines.flow.StateFlow

/** Counters derived from the event stream. Implemented in `metrics/`. */
interface LiveStatsApi {
    /** Current counters. */
    val counters: StateFlow<LiveCounters>
}
