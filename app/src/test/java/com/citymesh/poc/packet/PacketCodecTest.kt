package com.citymesh.poc.packet

import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketCodecTest {
    private val dataPacket =
        Packet(
            type = PacketType.DATA,
            runId = 1,
            originId = 3,
            seq = 42,
            lastHopId = 3,
            ttl = 7,
            hops = 0,
            sentAt = 1_764_441_600_000,
            payload = PayloadPattern.fill(originId = 3, seq = 42, length = 5),
        )

    @Test
    fun `encode matches SPEC data vector`() {
        assertArrayEquals(hex(DATA_VECTOR), PacketCodec.encode(dataPacket))
    }

    @Test
    fun `encode matches SPEC relayed vector`() {
        val relayed = dataPacket.copy(lastHopId = 5, ttl = 6, hops = 1)
        assertArrayEquals(hex(RELAYED_VECTOR), PacketCodec.encode(relayed))
    }

    @Test
    fun `decode returns the SPEC data vector packet`() {
        val result = PacketCodec.decode(hex(DATA_VECTOR), dataPacketSize = 24)
        assertEquals(DecodeResult.Ok(dataPacket), result)
    }

    @Test
    fun `decode rejects data of another size`() {
        assertEquals(DecodeResult.Error("bad_size=24"), PacketCodec.decode(hex(DATA_VECTOR), dataPacketSize = 220))
    }

    @Test
    fun `decode rejects a changed payload byte`() {
        val bytes = hex(DATA_VECTOR).also { it[20] = 0 }
        assertEquals(DecodeResult.Error("pattern_mismatch"), PacketCodec.decode(bytes, dataPacketSize = 24))
    }

    @Test
    fun `decode rejects unknown type`() {
        val bytes = hex(DATA_VECTOR).also { it[0] = 9 }
        assertEquals(DecodeResult.Error("unknown_type=9"), PacketCodec.decode(bytes, dataPacketSize = 24))
    }

    @Test
    fun `decode rejects origin zero`() {
        val bytes = hex(DATA_VECTOR).also { it[4] = 0 }
        assertEquals(DecodeResult.Error("bad_origin=0"), PacketCodec.decode(bytes, dataPacketSize = 24))
    }

    @Test
    fun `decode rejects too short input`() {
        assertEquals(DecodeResult.Error("length=10"), PacketCodec.decode(ByteArray(10), dataPacketSize = 24))
    }

    @Test
    fun `full size data packet round trips`() {
        val packet = dataPacket.copy(seq = 4_000_000_000, payload = PayloadPattern.fill(3, 4_000_000_000, 201))
        val result = PacketCodec.decode(PacketCodec.encode(packet), dataPacketSize = 220)
        assertEquals(DecodeResult.Ok(packet), result)
    }

    @Test
    fun `reason strings contain no commas`() {
        val result = PacketCodec.decode(ByteArray(300), dataPacketSize = 24)
        assertTrue(result is DecodeResult.Error && !result.reason.contains(','))
    }

    companion object {
        const val DATA_VECTOR = "01 00 01 00 03 00 00 00 2a 00 03 07 00 01 9a d0 ea 30 00 9f a6 ad b4 bb"
        const val RELAYED_VECTOR = "01 00 01 00 03 00 00 00 2a 00 05 06 01 01 9a d0 ea 30 00 9f a6 ad b4 bb"

        fun hex(text: String): ByteArray =
            text
                .split(' ', '\n')
                .filter { it.isNotBlank() }
                .map { it.toInt(16).toByte() }
                .toByteArray()
    }
}
