package com.citymesh.poc.radio

import com.citymesh.poc.contract.BurstTag
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.PacketType

/**
 * Queue of bursts (CONTROL first, then FIFO) with a limit of concurrent advertising sets. Pure logic: it decides what to
 * start; [start] does the starting. Not thread-safe: [BleRadio] calls it from one thread only.
 * See SPEC §6.2.
 */
class BurstQueue(
    private val start: (BurstItem) -> Unit,
) {
    private val waitingControl = ArrayDeque<BurstItem>()
    private val waiting = ArrayDeque<BurstItem>()

    /** Bursts waiting, not counting running ones. */
    var queueDepth: Int = 0
        private set

    /** Bursts currently starting or advertising. */
    var active: Int = 0
        private set

    /** Current limit of concurrent sets. */
    var maxSets: Int = Constants.MAX_SETS_START
        private set

    /** Adds [item] behind the waiting items of its class and starts bursts while sets are free. */
    fun enqueue(item: BurstItem) {
        queueOf(item.tag).addLast(item)
        pump()
    }

    /**
     * Records the start result of [item]. On [StartOutcome.TooMany] the limit drops to
     * `max(1, other active)` and [item] goes back to the head; a [StartOutcome.Failed] item is
     * dropped. Free slots are refilled right away.
     */
    fun onStartResult(
        item: BurstItem,
        outcome: StartOutcome,
    ) {
        if (outcome == StartOutcome.Started) return
        active = maxOf(0, active - 1)
        if (outcome == StartOutcome.TooMany) {
            maxSets = maxOf(1, active)
            queueOf(item.tag).addFirst(item)
        }
        pump()
    }

    /** A running burst ended; starts the next one. */
    fun onBurstEnded() {
        active = maxOf(0, active - 1)
        pump()
    }

    /** Removes the first waiting item with [tag]; returns false if none is waiting. See SPEC §6.2. */
    fun remove(tag: BurstTag): Boolean {
        val queue = queueOf(tag)
        val index = queue.indexOfFirst { it.tag == tag }
        if (index < 0) return false
        queue.removeAt(index)
        updateDepth()
        return true
    }

    /** Drops every waiting DATA item; HELLO and CONTROL stay. */
    fun clearData() {
        waiting.removeAll { it.tag.type == PacketType.DATA }
        updateDepth()
    }

    /** Tries [Constants.MAX_SETS_START] sets again; a lowered limit is not kept across runs. */
    fun resetMaxSets() {
        maxSets = Constants.MAX_SETS_START
        pump()
    }

    /** Drops everything waiting; running bursts are the caller's to stop. */
    fun clear() {
        waitingControl.clear()
        waiting.clear()
        updateDepth()
        active = 0
    }

    private fun pump() {
        while (active < maxSets) {
            val next = waitingControl.removeFirstOrNull() ?: waiting.removeFirstOrNull() ?: break
            active++
            updateDepth()
            start(next)
        }
        updateDepth()
    }

    private fun queueOf(tag: BurstTag) = if (tag.type == PacketType.CONTROL) waitingControl else waiting

    private fun updateDepth() {
        queueDepth = waitingControl.size + waiting.size
    }
}
