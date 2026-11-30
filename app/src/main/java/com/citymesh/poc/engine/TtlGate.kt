package com.citymesh.poc.engine

/** A packet received with `ttl == 0` is not relayed (SPEC §5.1 step 7). */
object TtlGate {
    /** True if a packet received with [ttl] may be relayed. */
    fun canRelay(ttl: Int): Boolean = ttl > 0
}
