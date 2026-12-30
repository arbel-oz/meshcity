package com.citymesh.poc.radio

import com.citymesh.poc.contract.BurstParams
import com.citymesh.poc.contract.BurstTag
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class BurstQueueTest {
    private val started = mutableListOf<BurstItem>()
    private val queue = BurstQueue { started += it }

    private val params = BurstParams(2_000, SecondaryPhy.PHY_2M, TxPower.HIGH)

    private fun item(
        seq: Long,
        type: PacketType = PacketType.DATA,
    ) = BurstItem(ByteArray(24), params, BurstTag(type, 1, seq))

    @Test
    fun `starts up to four bursts and queues the rest`() {
        repeat(6) { queue.enqueue(item(it.toLong())) }
        assertEquals(4, started.size)
        assertEquals(4, queue.active)
        assertEquals(2, queue.queueDepth)
    }

    @Test
    fun `ended burst starts the next in fifo order`() {
        repeat(5) { queue.enqueue(item(it.toLong())) }
        queue.onBurstEnded()
        assertEquals(4L, started.last().tag.seq)
        assertEquals(0, queue.queueDepth)
    }

    @Test
    fun `too many lowers the limit and requeues at the head`() {
        repeat(4) { queue.enqueue(item(it.toLong())) }
        val rejected = started[3]
        queue.onStartResult(rejected, StartOutcome.TooMany)
        assertEquals(3, queue.maxSets)
        assertEquals(1, queue.queueDepth)
        queue.onBurstEnded()
        assertSame(rejected, started.last())
    }

    @Test
    fun `too many with nothing else running retries at limit one`() {
        queue.enqueue(item(0))
        queue.onStartResult(started[0], StartOutcome.TooMany)
        assertEquals(1, queue.maxSets)
        assertEquals(2, started.size)
        assertEquals(1, queue.active)
    }

    @Test
    fun `failed start drops the item and frees the slot`() {
        repeat(5) { queue.enqueue(item(it.toLong())) }
        queue.onStartResult(started[0], StartOutcome.Failed("status=2"))
        assertEquals(5, started.size)
        assertEquals(4, queue.active)
        assertEquals(0, queue.queueDepth)
    }

    @Test
    fun `control goes before waiting data`() {
        repeat(6) { queue.enqueue(item(it.toLong())) }
        queue.enqueue(item(9, PacketType.CONTROL))
        queue.onBurstEnded()
        assertEquals(PacketType.CONTROL, started.last().tag.type)
    }

    @Test
    fun `clear data keeps hello and control`() {
        repeat(6) { queue.enqueue(item(it.toLong())) }
        queue.enqueue(item(7, PacketType.HELLO))
        queue.enqueue(item(8, PacketType.CONTROL))
        queue.clearData()
        assertEquals(2, queue.queueDepth)
    }

    @Test
    fun `reset brings the set limit back`() {
        repeat(6) { queue.enqueue(item(it.toLong())) }
        queue.onStartResult(started[3], StartOutcome.TooMany)
        assertEquals(3, queue.maxSets)
        queue.resetMaxSets()
        assertEquals(4, queue.maxSets)
        assertEquals(4, queue.active)
    }

    @Test
    fun `remove drops a waiting item but not a running one`() {
        repeat(6) { queue.enqueue(item(it.toLong())) }
        assertEquals(true, queue.remove(BurstTag(PacketType.DATA, 1, 5)))
        assertEquals(1, queue.queueDepth)
        assertEquals(false, queue.remove(BurstTag(PacketType.DATA, 1, 0)))
        assertEquals(false, queue.remove(BurstTag(PacketType.DATA, 1, 5)))
        queue.onBurstEnded()
        assertEquals(4L, started.last().tag.seq)
        assertEquals(0, queue.queueDepth)
    }
}
