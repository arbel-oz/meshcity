package com.citymesh.poc.packet

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.HelloInfo
import com.citymesh.poc.contract.HelloStatus
import com.citymesh.poc.contract.RunPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HelloPayloadTest {
    @Test
    fun `hello round trips and drops max data length`() {
        val info =
            HelloInfo(
                capabilities = Capabilities(true, true, false, 1650),
                maxSetsObserved = 4,
                appVersionCode = 1,
                status = HelloStatus(RunPhase.JOIN, 87, 300, 0xFFFF_FFFFL, "Dana"),
            )
        val payload = HelloPayload.encode(info)
        assertEquals(201, payload.size)
        assertEquals(0b011, payload[0].toInt())
        val expected = info.copy(capabilities = info.capabilities.copy(maxAdvertisingDataLength = 0))
        assertEquals(expected, HelloPayload.decode(payload))
    }

    @Test
    fun `unknown battery and a long name survive`() {
        val status = HelloStatus(RunPhase.IDLE, null, 0, 1, "א".repeat(20))
        val info = HelloInfo(Capabilities(true, true, true, 0), 4, 1, status)
        val decoded = HelloPayload.decode(HelloPayload.encode(info))?.status
        assertNull(decoded?.batteryPct)
        assertEquals("א".repeat(12), decoded?.name) // 24 bytes
    }

    @Test
    fun `wrong length decodes to null`() {
        assertNull(HelloPayload.decode(ByteArray(10)))
    }
}
