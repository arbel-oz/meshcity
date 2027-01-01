package com.citymesh.poc.engine

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.RunConfig

/**
 * Own DATA messages that nobody has repeated yet, and when to send them again (SPEC §5.6). Pure
 * logic; the engine owns the timers and the radio calls.
 */
class ResendScheduler {
    private class Entry(
        val packet: Packet,
        var burstStartedAtMs: Long? = null,
        var isBurstExpected: Boolean = true,
        var attempts: Int = 0,
        var isResent: Boolean = false,
        var waitId: Long = NO_WAIT,
    )

    private val entries = mutableMapOf<Long, Entry>() // by seq
    private var timer = RepeatTimer(RunConfig.DEFAULT.burstMs)
    private var resendMax = 0
    private var lastWaitId = NO_WAIT

    /** Forgets every message and sample; called when a run begins ([config] = its) or ends. */
    fun begin(config: RunConfig) {
        entries.clear()
        timer = RepeatTimer(config.burstMs)
        resendMax = config.resendMax
    }

    /** Our own [packet] is about to be queued. */
    fun sent(packet: Packet) {
        if (resendMax > 0 && TtlGate.canRelay(packet.ttl)) entries[packet.seq] = Entry(packet)
    }

    /** A burst of message [seq] is on air; returns the wait to start, if one is needed. */
    fun burstStarted(
        seq: Long,
        atMs: Long,
    ): ResendWait? {
        val entry = entries[seq]?.takeIf { it.isBurstExpected } ?: return null
        entry.isBurstExpected = false
        if (entry.burstStartedAtMs == null) entry.burstStartedAtMs = atMs
        return if (entry.attempts < resendMax) newWait(entry) else null
    }

    /**
     * Another phone repeated message [seq]. Returns the time since its first burst started, or null
     * if it is not the first repeat or resending is off.
     */
    fun repeatHeard(
        seq: Long,
        atMs: Long,
    ): Long? {
        val entry = entries.remove(seq) ?: return null
        val startedAtMs = entry.burstStartedAtMs ?: return 0
        val delayMs = (atMs - startedAtMs).coerceAtLeast(0)
        if (!entry.isResent) timer.addSample(delayMs)
        return delayMs
    }

    /** [wait] is over; null if it no longer matters. */
    fun due(
        wait: ResendWait,
        queueDepth: Int,
    ): ResendDecision? {
        val entry = entries[wait.seq]?.takeIf { it.waitId == wait.id } ?: return null
        entry.attempts++
        entry.waitId = NO_WAIT
        if (queueDepth >= Constants.RESEND_MAX_QUEUE) {
            return ResendDecision.Skip(entry.packet, if (entry.attempts < resendMax) newWait(entry) else null)
        }
        entry.isResent = true
        entry.isBurstExpected = true
        timer.backOff()
        return ResendDecision.Resend(entry.packet, entry.attempts)
    }

    private fun newWait(entry: Entry): ResendWait {
        lastWaitId++
        entry.waitId = lastWaitId
        return ResendWait(lastWaitId, entry.packet.seq, timer.waitMs())
    }

    private companion object {
        const val NO_WAIT = 0L
    }
}
