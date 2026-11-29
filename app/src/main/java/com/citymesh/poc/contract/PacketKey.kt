package com.citymesh.poc.contract

/** Identity of a packet for duplicate filtering. See SPEC §3. */
data class PacketKey(
    val type: PacketType,
    val originId: Int,
    val seq: Long,
)
