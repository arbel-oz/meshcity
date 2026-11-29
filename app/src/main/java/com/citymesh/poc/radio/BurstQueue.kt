package com.citymesh.poc.radio

import com.citymesh.poc.contract.Constants

/**
 * FIFO of bursts with a limit of concurrent advertising sets. Pure logic: it decides what to
 * start; [start] does the starting. Not thread-safe: [BleRadio] calls it from one thread only.
 * See SPEC §6.2.
 */
class BurstQueue(
    private val start: (BurstItem) -> Unit,
) {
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

    /** Adds [item] at the end and starts bursts while sets are free. */
    fun enqueue(item: BurstItem) {
        waiting.addLast(item)
        pump()
    }

    /**
     * Records the start result of [item]. On [StartOutcome.TooMany] the limit drops to
     * `max(1, other active)` and [item] goes back to the head. Returns true if [maxSets] changed.
     */
    fun onStartResult(
        item: BurstItem,
        outcome: StartOutcome,
    ): Boolean {
        if (outcome == StartOutcome.Started) return false
        active--
        if (outcome is StartOutcome.Failed) {
            pump()
            return false
        }
        val newLimit = maxOf(1, active)
        val changed = newLimit != maxSets
        maxSets = newLimit
        waiting.addFirst(item)
        queueDepth = waiting.size
        return changed
    }

    /** A running burst ended; starts the next one. */
    fun onBurstEnded() {
        active = maxOf(0, active - 1)
        pump()
    }

    /** Drops everything waiting; running bursts are the caller's to stop. */
    fun clear() {
        waiting.clear()
        queueDepth = 0
        active = 0
    }

    private fun pump() {
        while (active < maxSets) {
            val next = waiting.removeFirstOrNull() ?: break
            active++
            queueDepth = waiting.size
            start(next)
        }
        queueDepth = waiting.size
    }
}
