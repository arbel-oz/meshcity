package com.citymesh.poc.contract

/**
 * What one phone received from one origin in a run (SPEC §4.3 RESULT). A delta is
 * `receive time − sentAt` on two different clocks; null = nothing received.
 *
 * @property minDirectDeltaMs smallest delta of packets received without a relay.
 */
data class OriginResult(
    val received: Int = 0,
    val minDirectDeltaMs: Int? = null,
    val p50DeltaMs: Int? = null,
    val p95DeltaMs: Int? = null,
)
