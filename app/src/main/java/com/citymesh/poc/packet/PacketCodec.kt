package com.citymesh.poc.packet

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketType
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encodes and decodes packets: 19-byte big-endian header plus payload. See SPEC §3–§4. */
object PacketCodec {
    private val VALID_IDS = 1..Constants.MAX_ORIGIN_ID

    /**
     * Encodes [packet]. Throws [IllegalArgumentException] on out-of-range fields or a size
     * outside 24..220 (programmer error).
     */
    fun encode(packet: Packet): ByteArray {
        val size = Constants.HEADER_SIZE + packet.payload.size
        require(size in Constants.MIN_PACKET_SIZE..Constants.MAX_PACKET_SIZE) { "packet size out of range: $size" }
        val buffer = ByteBuffer.allocate(size).order(ByteOrder.BIG_ENDIAN)
        buffer.putU8(packet.type.code)
        buffer.putU16(packet.runId)
        buffer.putU16(packet.originId)
        buffer.putU32(packet.seq)
        buffer.putU16(packet.lastHopId)
        buffer.putU8(packet.ttl)
        buffer.putU8(packet.hops)
        buffer.putU48(packet.sentAt)
        buffer.put(packet.payload)
        return buffer.array()
    }

    /**
     * Decodes [bytes]. A DATA packet must be exactly [dataPacketSize] bytes and carry the
     * [PayloadPattern]; HELLO and CONTROL must be 220 bytes, and a CONTROL must have a valid
     * [ControlPayload]. A CHAT has any size and a valid [ChatPayload]. Anything else is a [DecodeResult.Error].
     */
    fun decode(
        bytes: ByteArray,
        dataPacketSize: Int,
    ): DecodeResult {
        if (bytes.size !in Constants.MIN_PACKET_SIZE..Constants.MAX_PACKET_SIZE) return corrupt("length=${bytes.size}")
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val typeCode = buffer.getU8()
        val type = PacketType.fromCode(typeCode) ?: return corrupt("unknown_type=$typeCode")
        val expectedSize =
            when (type) {
                PacketType.DATA -> dataPacketSize
                PacketType.HELLO, PacketType.CONTROL -> Constants.MAX_PACKET_SIZE
                PacketType.CHAT -> bytes.size // as long as its text
            }
        if (bytes.size != expectedSize) return corrupt("bad_size=${bytes.size}")
        val runId = buffer.getU16()
        val originId = buffer.getU16()
        val seq = buffer.getU32()
        val lastHopId = buffer.getU16()
        val ttl = buffer.getU8()
        val hops = buffer.getU8()
        val sentAt = buffer.getU48()
        if (originId !in VALID_IDS) return corrupt("bad_origin=$originId")
        if (lastHopId !in VALID_IDS) return corrupt("bad_last_hop=$lastHopId")
        val payload = ByteArray(buffer.remaining()).also { buffer.get(it) }
        if (type == PacketType.DATA && !PayloadPattern.matches(originId, seq, payload)) {
            return corrupt("pattern_mismatch")
        }
        if (type == PacketType.CONTROL) {
            val control = ControlPayload.decode(payload)
            if (control is ControlDecodeResult.Error) return corrupt(control.reason)
        }
        if (type == PacketType.CHAT && ChatPayload.decode(payload) == null) return corrupt("bad_chat")
        return DecodeResult.Ok(Packet(type, runId, originId, seq, lastHopId, ttl, hops, sentAt, payload))
    }

    private fun corrupt(reason: String): DecodeResult = DecodeResult.Error(reason)
}
