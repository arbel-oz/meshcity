package com.citymesh.poc.contract

/** Identity of a packet for duplicate filtering: `(type, runId, originId, seq)`. See SPEC §3. */
data class PacketKey(
    val type: PacketType,
    val runId: Int,
    val originId: Int,
    val seq: Long,
)
