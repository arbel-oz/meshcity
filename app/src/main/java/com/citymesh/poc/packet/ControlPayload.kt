package com.citymesh.poc.packet

import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.GeoPosition
import com.citymesh.poc.contract.OriginResult
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunResult
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encodes and decodes the CONTROL payload (JOIN, START, STOP, results). See SPEC §4.3. */
object ControlPayload {
    private const val SUBTYPE_JOIN = 1
    private const val SUBTYPE_START = 2
    private const val SUBTYPE_STOP = 3
    private const val SUBTYPE_RESULT_REQUEST = 4
    private const val SUBTYPE_RESULT = 5
    private const val NO_DELTA = Int.MAX_VALUE
    private const val U16_MAX = 0xFFFF
    private const val NO_POSITION = 0xFFFF // in accuracyM

    /** Returns the 201-byte payload for [message]. Unused bytes are zero. */
    fun encode(message: ControlMessage): ByteArray {
        val buffer = ByteBuffer.allocate(FIXED_PAYLOAD_LENGTH).order(ByteOrder.BIG_ENDIAN)
        when (message) {
            is ControlMessage.Join -> {
                buffer.putU8(SUBTYPE_JOIN)
                buffer.putU16(message.heardMask)
                buffer.putU16(message.stoppedRunId)
            }
            ControlMessage.Stop -> buffer.putU8(SUBTYPE_STOP)
            is ControlMessage.ResultRequest -> {
                buffer.putU8(SUBTYPE_RESULT_REQUEST)
                buffer.putU16(message.missingPage0)
                buffer.putU16(message.missingPage1)
            }
            is ControlMessage.Result -> putResult(buffer, message)
            is ControlMessage.Start -> putStart(buffer, message)
        }
        return buffer.array()
    }

    /** Decodes a CONTROL payload. */
    fun decode(payload: ByteArray): ControlDecodeResult {
        if (payload.size != FIXED_PAYLOAD_LENGTH) {
            return ControlDecodeResult.Error("control_length=${payload.size}")
        }
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        return when (val subtype = buffer.getU8()) {
            SUBTYPE_JOIN -> ControlDecodeResult.Ok(ControlMessage.Join(buffer.getU16(), buffer.getU16()))
            SUBTYPE_START -> getStart(buffer)
            SUBTYPE_STOP -> ControlDecodeResult.Ok(ControlMessage.Stop)
            SUBTYPE_RESULT_REQUEST ->
                ControlDecodeResult.Ok(ControlMessage.ResultRequest(buffer.getU16(), buffer.getU16()))
            SUBTYPE_RESULT -> getResult(buffer)
            else -> ControlDecodeResult.Error("bad_subtype=$subtype")
        }
    }

    private fun putResult(
        buffer: ByteBuffer,
        message: ControlMessage.Result,
    ) {
        val r = message.result
        require(r.origins.size == RunResult.ORIGINS_PER_PAGE) { "a page has 8 origins: ${r.origins.size}" }
        buffer.putU8(SUBTYPE_RESULT)
        buffer.putU8(message.page)
        buffer.putU16(r.sent.coerceAtMost(U16_MAX))
        buffer.putU32(r.relayed.toLong())
        buffer.putU32(r.suppressed.toLong())
        listOf(
            r.maxQueueDepth,
            r.advErrors,
            r.scanErrors,
            r.corrupt,
        ).forEach { buffer.putU16(it.coerceAtMost(U16_MAX)) }
        r.origins.forEach { origin ->
            buffer.putU16(origin.received.coerceAtMost(U16_MAX))
            listOf(origin.minDirectDeltaMs, origin.p50DeltaMs, origin.p95DeltaMs).forEach {
                buffer.putInt(it ?: NO_DELTA)
            }
        }
        buffer.putU16(r.resent.coerceAtMost(U16_MAX))
        buffer.putInt(r.position?.latE7 ?: 0)
        buffer.putInt(r.position?.lonE7 ?: 0)
        buffer.putU16(r.position?.accuracyM?.coerceIn(0, NO_POSITION - 1) ?: NO_POSITION)
    }

    private fun getResult(buffer: ByteBuffer): ControlDecodeResult {
        fun delta(): Int? = buffer.getInt().takeIf { it != NO_DELTA }
        val page = buffer.getU8()
        if (page > 1) return ControlDecodeResult.Error("bad_page=$page")
        val result =
            RunResult(
                sent = buffer.getU16(),
                relayed = buffer.getU32().toInt(),
                suppressed = buffer.getU32().toInt(),
                maxQueueDepth = buffer.getU16(),
                advErrors = buffer.getU16(),
                scanErrors = buffer.getU16(),
                corrupt = buffer.getU16(),
                origins = List(RunResult.ORIGINS_PER_PAGE) { OriginResult(buffer.getU16(), delta(), delta(), delta()) },
                resent = buffer.getU16(),
                position =
                    GeoPosition(latE7 = buffer.getInt(), lonE7 = buffer.getInt(), accuracyM = buffer.getU16())
                        .takeIf { it.accuracyM != NO_POSITION },
            )
        return ControlDecodeResult.Ok(ControlMessage.Result(page, result))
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
        buffer.putU8(c.resendMax)
        buffer.putU8(c.gpsLog)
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
        val whole = config.copy(resendMax = buffer.getU8(), gpsLog = buffer.getU8())
        return ControlDecodeResult.Ok(ControlMessage.Start(startAtMs, whole, rosterMask))
    }
}
