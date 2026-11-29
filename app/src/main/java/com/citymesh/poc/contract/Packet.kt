package com.citymesh.poc.contract

/**
 * A decoded packet: the 19-byte header fields plus the raw payload. See SPEC §3.
 *
 * Unsigned header fields are held in larger signed types (CONVENTIONS §2.3).
 * Relays change only [lastHopId], [ttl] and [hops].
 */
data class Packet(
    val type: PacketType,
    val runId: Int,
    val originId: Int,
    val seq: Long,
    val lastHopId: Int,
    val ttl: Int,
    val hops: Int,
    val sentAt: Long,
    val payload: ByteArray,
) {
    /** Duplicate-filter key `(type, originId, seq)`. See SPEC §3. */
    val key: PacketKey get() = PacketKey(type, originId, seq)

    override fun equals(other: Any?): Boolean =
        other is Packet &&
            type == other.type &&
            runId == other.runId &&
            originId == other.originId &&
            seq == other.seq &&
            lastHopId == other.lastHopId &&
            ttl == other.ttl &&
            hops == other.hops &&
            sentAt == other.sentAt &&
            payload.contentEquals(other.payload)

    override fun hashCode(): Int {
        var result = key.hashCode()
        result = 31 * result + runId
        result = 31 * result + lastHopId
        result = 31 * result + ttl
        result = 31 * result + hops
        result = 31 * result + sentAt.hashCode()
        result = 31 * result + payload.contentHashCode()
        return result
    }
}

/** Identity of a packet for duplicate filtering. See SPEC §3. */
data class PacketKey(
    val type: PacketType,
    val originId: Int,
    val seq: Long,
)
