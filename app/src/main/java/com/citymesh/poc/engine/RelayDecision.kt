package com.citymesh.poc.engine

import com.citymesh.poc.contract.Packet

/** What to do when a relay timer fires. See SPEC §5.3. */
sealed interface RelayDecision {
    /** Relay [copy] (ttl − 1, hops + 1, lastHopId = me). */
    data class Relay(
        val copy: Packet,
    ) : RelayDecision

    /** Stay silent; [heard] = distinct phones heard, including the first sender. */
    data class Suppress(
        val packet: Packet,
        val heard: Int,
    ) : RelayDecision
}
