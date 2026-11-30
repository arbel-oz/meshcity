package com.citymesh.poc.engine

/** Drops packets weaker than `minRssi` (SPEC §5.1 step 3). −127 lets everything through. */
object RssiGate {
    /** True if a packet received at [rssiDbm] passes with threshold [minRssiDbm]. */
    fun passes(
        rssiDbm: Int,
        minRssiDbm: Int,
    ): Boolean = rssiDbm >= minRssiDbm
}
