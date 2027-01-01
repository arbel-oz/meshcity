package com.citymesh.poc.contract

/**
 * Delivery from [originId] to [receiverId] in one run; latencies are null if clocks cannot be
 * compared, [distanceM] is null if a position is missing.
 */
data class PairResult(
    val originId: Int,
    val receiverId: Int,
    val sent: Int,
    val received: Int,
    val p50LatencyMs: Long?,
    val p95LatencyMs: Long?,
    val distanceM: Int? = null,
)
