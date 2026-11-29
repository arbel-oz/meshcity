package com.citymesh.poc.packet

import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Outcome of [ControlPayload.decode]. */
sealed interface ControlDecodeResult {
    /** A valid CONTROL message. */
    data class Ok(
        val message: ControlMessage,
    ) : ControlDecodeResult

    /** Invalid payload; [reason] contains no commas. */
    data class Error(
        val reason: String,
    ) : ControlDecodeResult
}

/** Encodes and decodes the CONTROL payload (JOIN, START). See SPEC §4.3. */
object ControlPayload {
    private const val SUBTYPE_JOIN = 1
    private const val SUBTYPE_START = 2

    /** Returns the 201-byte payload for [message]. Unused bytes are zero. */
    fun encode(message: ControlMessage): ByteArray {
        val buffer = ByteBuffer.allocate(HelloPayload.LENGTH).order(ByteOrder.BIG_ENDIAN)
        when (message) {
            ControlMessage.Join -> buffer.putU8(SUBTYPE_JOIN)
            is ControlMessage.Start -> putStart(buffer, message)
        }
        return buffer.array()
    }

    /** Decodes a CONTROL payload. */
    fun decode(payload: ByteArray): ControlDecodeResult {
        if (payload.size != HelloPayload.LENGTH) return ControlDecodeResult.Error("control_length=${payload.size}")
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        return when (val subtype = buffer.getU8()) {
            SUBTYPE_JOIN -> ControlDecodeResult.Ok(ControlMessage.Join)
            SUBTYPE_START -> getStart(buffer)
            else -> ControlDecodeResult.Error("bad_subtype=$subtype")
        }
    }

    private fun putStart(
        buffer: ByteBuffer,
        start: ControlMessage.Start,
    ) {
        val c = start.config
        buffer.putU8(SUBTYPE_START)
        buffer.putU48(start.startAtMs)
        buffer.putU16(c.burstMs)
        buffer.putU8(c.secondaryPhy.code)
        buffer.putU8(c.txPower.code)
        buffer.putU8(c.ttl)
        buffer.putU8(c.k)
        buffer.putU16(c.backoffMinMs)
        buffer.putU16(c.backoffMaxMs)
        buffer.putU8(c.jitterMaxMs)
        require(c.minRssi in Byte.MIN_VALUE..Byte.MAX_VALUE) { "minRssi out of range: ${c.minRssi}" }
        buffer.put(c.minRssi.toByte())
        buffer.putU16(c.rateMilliPerSec)
        buffer.putU8(c.rateJitterPct)
        buffer.putU16(c.messageCount)
        buffer.putU8(c.graceSec)
        buffer.putU8(c.packetSize)
        buffer.putU16(start.rosterMask)
    }

    private fun getStart(buffer: ByteBuffer): ControlDecodeResult {
        val startAtMs = buffer.getU48()
        val burstMs = buffer.getU16()
        val phyCode = buffer.getU8()
        val powerCode = buffer.getU8()
        val phy = SecondaryPhy.fromCode(phyCode) ?: return ControlDecodeResult.Error("bad_phy=$phyCode")
        val power = TxPower.fromCode(powerCode) ?: return ControlDecodeResult.Error("bad_tx_power=$powerCode")
        val config =
            RunConfig(
                burstMs = burstMs,
                secondaryPhy = phy,
                txPower = power,
                ttl = buffer.getU8(),
                k = buffer.getU8(),
                backoffMinMs = buffer.getU16(),
                backoffMaxMs = buffer.getU16(),
                jitterMaxMs = buffer.getU8(),
                minRssi = buffer.get().toInt(),
                rateMilliPerSec = buffer.getU16(),
                rateJitterPct = buffer.getU8(),
                messageCount = buffer.getU16(),
                graceSec = buffer.getU8(),
                packetSize = buffer.getU8(),
            )
        val rosterMask = buffer.getU16()
        return ControlDecodeResult.Ok(ControlMessage.Start(startAtMs, config, rosterMask))
    }
}
