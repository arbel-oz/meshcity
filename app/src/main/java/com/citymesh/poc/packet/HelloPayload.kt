package com.citymesh.poc.packet

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.HelloInfo
import com.citymesh.poc.contract.HelloStatus
import com.citymesh.poc.contract.RunPhase
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encodes and decodes the HELLO payload. See SPEC §4.2. */
object HelloPayload {
    /** Payload length of HELLO and CONTROL: 220 − 19. */
    const val LENGTH: Int = FIXED_PAYLOAD_LENGTH

    private const val FLAG_EXT_ADV = 0b001
    private const val FLAG_PHY_2M = 0b010
    private const val FLAG_PHY_CODED = 0b100
    private const val BATTERY_UNKNOWN = 255

    /** Returns the [LENGTH]-byte payload for [info]. */
    fun encode(info: HelloInfo): ByteArray {
        val caps = info.capabilities
        var flags = 0
        if (caps.hasExtendedAdvertising) flags = flags or FLAG_EXT_ADV
        if (caps.has2mPhy) flags = flags or FLAG_PHY_2M
        if (caps.hasCodedPhy) flags = flags or FLAG_PHY_CODED
        val buffer = ByteBuffer.allocate(LENGTH).order(ByteOrder.BIG_ENDIAN)
        buffer.putU8(flags)
        buffer.putU8(info.maxSetsObserved)
        buffer.putU16(info.appVersionCode)
        putStatus(buffer, info.status)
        return buffer.array()
    }

    /**
     * Decodes a HELLO payload. HELLO does not carry the maximum advertising data length, so
     * [Capabilities.maxAdvertisingDataLength] is 0 in the result. Returns null if it is malformed.
     */
    fun decode(payload: ByteArray): HelloInfo? {
        if (payload.size != LENGTH) return null
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        val flags = buffer.getU8()
        val maxSets = buffer.getU8()
        val appVersionCode = buffer.getU16()
        val status = getStatus(buffer) ?: return null
        val caps =
            Capabilities(
                hasExtendedAdvertising = flags and FLAG_EXT_ADV != 0,
                has2mPhy = flags and FLAG_PHY_2M != 0,
                hasCodedPhy = flags and FLAG_PHY_CODED != 0,
                maxAdvertisingDataLength = 0,
            )
        return HelloInfo(
            capabilities = caps,
            maxSetsObserved = maxSets,
            appVersionCode = appVersionCode,
            status = status,
        )
    }

    /** Cuts [name] to [Constants.MAX_NAME_BYTES] UTF-8 bytes without splitting a character. */
    fun trimName(name: String): String {
        var end = name.length
        while (name.substring(0, end).toByteArray(Charsets.UTF_8).size > Constants.MAX_NAME_BYTES) {
            end = name.offsetByCodePoints(end, -1)
        }
        return name.substring(0, end)
    }

    private fun putStatus(
        buffer: ByteBuffer,
        status: HelloStatus,
    ) {
        val name = trimName(status.name).toByteArray(Charsets.UTF_8)
        buffer.putU8(status.phase.ordinal)
        buffer.putU8(status.batteryPct ?: BATTERY_UNKNOWN)
        buffer.putU16(status.lastRunId)
        buffer.putU32(status.installId)
        buffer.putU8(name.size)
        buffer.put(name)
    }

    private fun getStatus(buffer: ByteBuffer): HelloStatus? {
        val phase = RunPhase.entries.getOrNull(buffer.getU8()) ?: return null
        val battery = buffer.getU8().takeIf { it != BATTERY_UNKNOWN }
        val lastRunId = buffer.getU16()
        val installId = buffer.getU32()
        val nameLength = buffer.getU8()
        if (nameLength > Constants.MAX_NAME_BYTES) return null
        val name = ByteArray(nameLength).also { buffer.get(it) }.toString(Charsets.UTF_8)
        return HelloStatus(phase, battery, lastRunId, installId, name)
    }
}
