package com.citymesh.poc.metrics

import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.PacketType
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveStatsTest {
    private val stats = LiveStats()

    private fun log(
        event: EventType,
        type: PacketType? = PacketType.DATA,
        queueDepth: Int? = null,
        detail: String? = null,
    ) = stats.log(MeshEvent(localTsMs = 0, event = event, type = type, queueDepth = queueDepth, detail = detail))

    @Test
    fun `counts data events`() {
        log(EventType.SENT, queueDepth = 2)
        log(EventType.RECEIVED)
        log(EventType.RECEIVED, type = PacketType.HELLO)
        log(EventType.DUPLICATE)
        log(EventType.RELAYED)
        log(EventType.SUPPRESSED)
        log(EventType.STATS, type = null, queueDepth = 5)
        val c = stats.counters.value
        assertEquals(1, c.sent)
        assertEquals(1, c.uniqueReceived)
        assertEquals(1, c.duplicates)
        assertEquals(1, c.relayed)
        assertEquals(1, c.suppressed)
        assertEquals(5, c.queueDepth)
    }

    @Test
    fun `armed phase resets the counters`() {
        log(EventType.SENT)
        log(EventType.PHASE, type = null, detail = "ARMED")
        assertEquals(0, stats.counters.value.sent)
    }

    @Test
    fun `a cancelled queued relay moves from relayed to suppressed`() {
        log(EventType.RELAYED)
        log(EventType.RELAYED)
        log(EventType.RELAY_CANCELLED)
        val c = stats.counters.value
        assertEquals(1, c.relayed)
        assertEquals(1, c.suppressed)
    }
}
