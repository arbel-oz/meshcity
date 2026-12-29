package com.citymesh.poc.engine

import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.RunConfig
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelaySchedulerTest {
    @Test
    fun `relays that are never answered do not pile up`() {
        val scheduler = RelayScheduler(Random(1))
        repeat(5_000) { i ->
            val hello = Packet(PacketType.HELLO, 0, 3, i.toLong(), 3, 7, 0, 1, ByteArray(201))
            scheduler.schedule(hello, -60, RelayParams.of(RunConfig.DEFAULT))
            scheduler.due(hello.key, 2)
        }
        assertEquals(1_024, scheduler.queuedSize)
    }

    private val scheduler = RelayScheduler(Random(1))
    private val params = RelayParams(k = 2, backoffMinMs = 20, backoffMaxMs = 300, jitterMaxMs = 0)

    @Test
    fun `delay is linear between weak and strong`() {
        assertEquals(20L, scheduler.delayMs(-100, params))
        assertEquals(160L, scheduler.delayMs(-70, params))
        assertEquals(300L, scheduler.delayMs(-40, params))
    }

    @Test
    fun `rssi outside the range is clamped`() {
        assertEquals(20L, scheduler.delayMs(-120, params))
        assertEquals(300L, scheduler.delayMs(-10, params))
    }

    @Test
    fun `jitter stays within its maximum`() {
        val withJitter = params.copy(jitterMaxMs = 50)
        repeat(100) { assertTrue(scheduler.delayMs(-100, withJitter) in 20L..70L) }
    }

    @Test
    fun `a relayed key stays queued and asks for removal once at k`() {
        val packet = Packet(PacketType.DATA, 1, 3, 42, 3, 7, 0, 1, ByteArray(5))
        scheduler.schedule(packet, -100, params)
        scheduler.due(packet.key, myId = 2)
        assertEquals(1, scheduler.queuedSize)
        assertNull(scheduler.heard(packet.key, 4))
        val relay = scheduler.heard(packet.key, 5)
        assertNotNull(relay)
        assertEquals(3, relay?.heard)
        assertEquals(2, relay?.copy?.lastHopId)
        assertNull(scheduler.heard(packet.key, 6))
        scheduler.forgetQueued(packet.key)
        assertEquals(0, scheduler.queuedSize)
    }
}
