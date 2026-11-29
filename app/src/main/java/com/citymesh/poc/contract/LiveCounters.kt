package com.citymesh.poc.contract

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
