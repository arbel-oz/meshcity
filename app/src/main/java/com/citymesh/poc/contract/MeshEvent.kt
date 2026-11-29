package com.citymesh.poc.contract

/**
 * One log row. Fields map 1:1 to the CSV columns of SPEC §8.2; null = empty cell.
 * [detail] must not contain commas (use `key=value;key=value`).
 */
data class MeshEvent(
    val localTsMs: Long,
    val event: EventType,
    val type: PacketType? = null,
    val originId: Int? = null,
    val seq: Long? = null,
    val lastHopId: Int? = null,
    val ttl: Int? = null,
    val hops: Int? = null,
    val rssi: Int? = null,
    val sentAt: Long? = null,
    val queueDepth: Int? = null,
    val detail: String? = null,
)
