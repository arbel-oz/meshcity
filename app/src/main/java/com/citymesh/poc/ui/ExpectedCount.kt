package com.citymesh.poc.ui

import com.citymesh.poc.contract.RunState

/**
 * DATA messages this phone should receive in a run: `(roster − 1) × messageCount`, or null
 * outside a run (the Run screen then keeps the last value).
 */
fun expectedReceived(run: RunState): Int? {
    val config = run.config ?: return null
    if (run.rosterIds.isEmpty()) return null
    return (run.rosterIds.size - 1) * config.messageCount
}
