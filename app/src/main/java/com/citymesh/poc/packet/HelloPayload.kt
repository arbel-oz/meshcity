package com.citymesh.poc.packet

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.HelloInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encodes and decodes the HELLO payload. See SPEC §4.2. */
object HelloPayload {
    /** Payload length of HELLO and CONTROL: 220 − 19. */
    const val LENGTH: Int = Constants.MAX_PACKET_SIZE - Constants.HEADER_SIZE

    private const val FLAG_EXT_ADV = 0b001
    private const val FLAG_PHY_2M = 0b010
    private const val FLAG_PHY_CODED = 0b100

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
        return buffer.array()
    }

    /**
     * Decodes a HELLO payload. HELLO does not carry the maximum advertising data length, so
     * [Capabilities.maxAdvertisingDataLength] is 0 in the result.
     */
    fun decode(payload: ByteArray): HelloInfo? {
        if (payload.size != LENGTH) return null
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        val flags = buffer.getU8()
        val maxSets = buffer.getU8()
        val appVersionCode = buffer.getU16()
        val caps =
            Capabilities(
                hasExtendedAdvertising = flags and FLAG_EXT_ADV != 0,
                has2mPhy = flags and FLAG_PHY_2M != 0,
                hasCodedPhy = flags and FLAG_PHY_CODED != 0,
                maxAdvertisingDataLength = 0,
            )
        return HelloInfo(capabilities = caps, maxSetsObserved = maxSets, appVersionCode = appVersionCode)
    }
}
