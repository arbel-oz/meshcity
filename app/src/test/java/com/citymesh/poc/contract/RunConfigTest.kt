package com.citymesh.poc.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RunConfigTest {
    @Test
    fun `defaults match SPEC section 1`() {
        val config = RunConfig.DEFAULT
        assertEquals(2_000, config.burstMs)
        assertEquals(SecondaryPhy.PHY_2M, config.secondaryPhy)
        assertEquals(TxPower.HIGH, config.txPower)
        assertEquals(7, config.ttl)
        assertEquals(2, config.k)
        assertEquals(20, config.backoffMinMs)
        assertEquals(300, config.backoffMaxMs)
        assertEquals(50, config.jitterMaxMs)
        assertEquals(-127, config.minRssi)
        assertEquals(500, config.rateMilliPerSec)
        assertEquals(20, config.rateJitterPct)
        assertEquals(100, config.messageCount)
        assertEquals(30, config.graceSec)
        assertEquals(220, config.packetSize)
        assertEquals(0, config.resendMax)
        assertEquals(0, config.gpsLog)
    }

    @Test
    fun `enum codes match SPEC section 4_3`() {
        assertEquals(PacketType.CONTROL, PacketType.fromCode(3))
        assertNull(PacketType.fromCode(9))
        assertEquals(SecondaryPhy.PHY_CODED, SecondaryPhy.fromCode(3))
        assertEquals(TxPower.ULTRA_LOW, TxPower.fromCode(0))
    }

    @Test
    fun `roster mask maps bit id minus 1`() {
        val start = ControlMessage.Start(startAtMs = 0, config = RunConfig.DEFAULT, rosterMask = 0b111)
        assertEquals(listOf(1, 2, 3), start.rosterIds)
    }
}
