package com.citymesh.poc.packet

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.HelloInfo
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
            )
        val payload = HelloPayload.encode(info)
        assertEquals(201, payload.size)
        assertEquals(0b011, payload[0].toInt())
        val expected = info.copy(capabilities = info.capabilities.copy(maxAdvertisingDataLength = 0))
        assertEquals(expected, HelloPayload.decode(payload))
    }

    @Test
    fun `wrong length decodes to null`() {
        assertNull(HelloPayload.decode(ByteArray(10)))
    }
}
