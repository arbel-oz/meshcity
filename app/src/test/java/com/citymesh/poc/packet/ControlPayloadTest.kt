package com.citymesh.poc.packet

import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.GeoPosition
import com.citymesh.poc.contract.OriginResult
import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunResult
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ControlPayloadTest {
    private val start =
        ControlMessage.Start(startAtMs = 1_764_441_615_000, config = RunConfig.DEFAULT, rosterMask = 0b111)

    private val startPacket =
        Packet(
            type = PacketType.CONTROL,
            runId = 1,
            originId = 1,
            seq = 1,
            lastHopId = 1,
            ttl = 7,
            hops = 0,
            sentAt = 1_764_441_600_000,
            payload = ControlPayload.encode(start),
        )

    @Test
    fun `start packet matches SPEC vector`() {
        val bytes = PacketCodec.encode(startPacket)
        assertEquals(220, bytes.size)
        assertArrayEquals(PacketCodecTest.hex(START_VECTOR_48), bytes.copyOfRange(0, 48))
        assertArrayEquals(ByteArray(172), bytes.copyOfRange(48, 220))
    }

    @Test
    fun `start round trips with non default values`() {
        val config =
            RunConfig(
                burstMs = 500,
                secondaryPhy = SecondaryPhy.PHY_CODED,
                txPower = TxPower.LOW,
                k = 4,
                minRssi = -70,
                rateMilliPerSec = 5_000,
                packetSize = 24,
                resendMax = 2,
                gpsLog = 1,
            )
        val message = ControlMessage.Start(startAtMs = 123, config = config, rosterMask = 0x7FFF)
        assertEquals(ControlDecodeResult.Ok(message), ControlPayload.decode(ControlPayload.encode(message)))
    }

    @Test
    fun `join round trips`() {
        val join = ControlMessage.Join(heardMask = 0x4001, stoppedRunId = 513)
        val payload = ControlPayload.encode(join)
        assertArrayEquals(PacketCodecTest.hex("01 40 01 02 01"), payload.copyOfRange(0, 5))
        assertEquals(ControlDecodeResult.Ok(join), ControlPayload.decode(payload))
    }

    @Test
    fun `stop round trips`() {
        val payload = ControlPayload.encode(ControlMessage.Stop)
        assertEquals(ControlDecodeResult.Ok(ControlMessage.Stop), ControlPayload.decode(payload))
    }

    @Test
    fun `result messages round trip`() {
        val request = ControlMessage.ResultRequest(missingPage0 = 0x7FFE, missingPage1 = 2)
        assertEquals(ControlDecodeResult.Ok(request), ControlPayload.decode(ControlPayload.encode(request)))
        val origins = List(8) { OriginResult(it, -it * 1_000_000, null, it) }
        val result = ControlMessage.Result(1, RunResult(100, 70_000, 5, 40, 1, 2, 3, origins))
        assertEquals(ControlDecodeResult.Ok(result), ControlPayload.decode(ControlPayload.encode(result)))
    }

    @Test
    fun `stop and result bytes are at the SPEC offsets`() {
        assertArrayEquals(PacketCodecTest.hex("03 00"), ControlPayload.encode(ControlMessage.Stop).copyOfRange(0, 2))
        val origins = listOf(OriginResult(9, -2, null, 258)) + List(7) { OriginResult() }
        val payload = ControlPayload.encode(ControlMessage.Result(1, RunResult(100, 70_000, 5, 40, 1, 2, 3, origins)))
        val expected =
            "05 01 00 64 00 01 11 70 00 00 00 05 00 28 00 01 00 02 00 03 " +
                "00 09 ff ff ff fe 7f ff ff ff 00 00 01 02"
        assertArrayEquals(PacketCodecTest.hex(expected), payload.copyOfRange(0, 34))
    }

    @Test
    fun `resend and gps fields are at the SPEC offsets`() {
        val config = RunConfig.DEFAULT.copy(resendMax = 3, gpsLog = 1)
        val startPayload = ControlPayload.encode(ControlMessage.Start(0, config, rosterMask = 0b11))
        assertArrayEquals(PacketCodecTest.hex("00 03 03 01 00"), startPayload.copyOfRange(26, 31))
        val position = GeoPosition(latE7 = 320_000_001, lonE7 = -2, accuracyM = 300)
        val result = RunResult(1, 0, 0, 0, 0, 0, 0, List(8) { OriginResult() }, resent = 258, position = position)
        val payload = ControlPayload.encode(ControlMessage.Result(0, result))
        val expected = "01 02 13 12 d0 01 ff ff ff fe 01 2c 00"
        assertArrayEquals(PacketCodecTest.hex(expected), payload.copyOfRange(132, 145))
        assertEquals(ControlDecodeResult.Ok(ControlMessage.Result(0, result)), ControlPayload.decode(payload))
        val noPosition = ControlPayload.encode(ControlMessage.Result(0, result.copy(position = null)))
        assertArrayEquals(PacketCodecTest.hex("ff ff"), noPosition.copyOfRange(142, 144))
    }

    @Test
    fun `unknown subtype is an error`() {
        val payload = ByteArray(HelloPayload.LENGTH).also { it[0] = 9 }
        assertEquals(ControlDecodeResult.Error("bad_subtype=9"), ControlPayload.decode(payload))
    }

    @Test
    fun `unknown phy is an error`() {
        val payload = ControlPayload.encode(start).also { it[9] = 7 }
        assertEquals(ControlDecodeResult.Error("bad_phy=7"), ControlPayload.decode(payload))
    }

    @Test
    fun `control packet with unknown subtype is corrupt`() {
        val payload = ControlPayload.encode(ControlMessage.Join(0, 0)).also { it[0] = 9 }
        val bytes = PacketCodec.encode(startPacket.copy(payload = payload))
        assertEquals(DecodeResult.Error("bad_subtype=9"), PacketCodec.decode(bytes, dataPacketSize = 220))
    }

    companion object {
        const val START_VECTOR_48 =
            "03 00 01 00 01 00 00 00 01 00 01 07 00 01 9a d0 ea 30 00 02 01 9a d0 ea 6a 98 07 d0 02 03 07 02 " +
                "00 14 01 2c 32 81 01 f4 14 00 64 1e dc 00 07 00"
    }
}
