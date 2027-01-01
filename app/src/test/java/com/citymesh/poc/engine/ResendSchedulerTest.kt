package com.citymesh.poc.engine

import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.RunConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResendSchedulerTest {
    private val resends = ResendScheduler().apply { begin(RunConfig(burstMs = 500, resendMax = 2)) }

    private fun packet(seq: Long) = Packet(PacketType.DATA, 1, 2, seq, 2, 7, 0, 0, ByteArray(5))

    private fun send(
        seq: Long,
        atMs: Long = 0,
    ): ResendWait {
        resends.sent(packet(seq))
        return checkNotNull(resends.burstStarted(seq, atMs))
    }

    @Test
    fun `repeat of a resent message is reported but not measured`() {
        val wait = send(1)
        assertEquals(ResendDecision.Resend(packet(1), 1), resends.due(wait, queueDepth = 0))
        assertEquals(4_000L, resends.burstStarted(1, 2_000)?.waitMs)
        assertEquals(2_500L, resends.repeatHeard(1, 2_500))
        assertEquals(4_000L, send(2).waitMs) // still doubled, no sample
        assertEquals(400L, resends.repeatHeard(2, 400))
        assertEquals(1_200L, send(3).waitMs) // 400 + 4 * 200
    }

    @Test
    fun `old waits and waits of an earlier run are ignored`() {
        val first = send(1)
        resends.due(first, queueDepth = 0)
        assertNull(resends.due(first, queueDepth = 0))
        resends.begin(RunConfig(burstMs = 500, resendMax = 2))
        val second = send(1)
        assertNull(resends.due(first, queueDepth = 0))
        assertEquals(ResendDecision.Resend(packet(1), 1), resends.due(second, queueDepth = 0))
    }

    @Test
    fun `last attempt skipped because of the queue ends the waiting`() {
        val first = resends.due(send(1), queueDepth = 8) as ResendDecision.Skip
        val last = resends.due(checkNotNull(first.nextWait), queueDepth = 8) as ResendDecision.Skip
        assertNull(last.nextWait)
    }
}
