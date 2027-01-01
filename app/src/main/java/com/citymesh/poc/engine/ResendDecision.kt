package com.citymesh.poc.engine

import com.citymesh.poc.contract.Packet

/** What to do when a wait ended without a repeat. See SPEC §5.6. */
sealed interface ResendDecision {
    /** Send [packet] again; this is attempt number [attempt]. */
    data class Resend(
        val packet: Packet,
        val attempt: Int,
    ) : ResendDecision

    /** The queue is too long: do not send, wait once more unless [nextWait] is null. */
    data class Skip(
        val packet: Packet,
        val nextWait: ResendWait?,
    ) : ResendDecision
}
