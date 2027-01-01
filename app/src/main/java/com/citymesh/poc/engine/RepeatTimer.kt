package com.citymesh.poc.engine

import com.citymesh.poc.contract.Constants
import kotlin.math.abs

/**
 * How long to wait for the first repeat of a message, from the repeats heard so far (SPEC §5.6).
 * Same arithmetic as TCP's retransmission timer, RFC 6298. Pure logic.
 */
class RepeatTimer(
    private val burstMs: Int,
) {
    private val minWaitMs = burstMs + Constants.RESEND_MARGIN_MS
    private val maxWaitMs = maxOf(Constants.RESEND_MAX_WAIT_MS, minWaitMs)
    private var averageMs: Double? = null
    private var deviationMs = 0.0
    private var backoff = 1L

    /** The wait for a burst that starts now. */
    fun waitMs(): Long {
        val average = averageMs
        val expectedMs = if (average == null) 2L * burstMs + 1_000 else (average + 4 * deviationMs).toLong()
        return (expectedMs.coerceIn(minWaitMs, maxWaitMs) * backoff).coerceAtMost(maxWaitMs)
    }

    /** A message that was never resent was first repeated [delayMs] after its burst started. */
    fun addSample(delayMs: Long) {
        val average = averageMs
        if (average == null) {
            averageMs = delayMs.toDouble()
            deviationMs = delayMs / 2.0
        } else {
            deviationMs = 0.75 * deviationMs + 0.25 * abs(average - delayMs)
            averageMs = 0.875 * average + 0.125 * delayMs
        }
        backoff = 1
    }

    /** A message was resent: doubles the waits until the next sample. */
    fun backOff() {
        backoff = (backoff * 2).coerceAtMost(MAX_BACKOFF)
    }

    private companion object {
        const val MAX_BACKOFF = 1_024L
    }
}
