package com.citymesh.poc.contract

/** Identifies a burst in BURST_START / BURST_END events. */
data class BurstTag(
    val type: PacketType,
    val originId: Int,
    val seq: Long,
)
