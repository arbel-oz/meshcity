package com.citymesh.poc.engine

import com.citymesh.poc.contract.RunConfig

/** The relay-related subset of a run's parameters. */
data class RelayParams(
    val k: Int,
    val backoffMinMs: Int,
    val backoffMaxMs: Int,
    val jitterMaxMs: Int,
) {
    companion object {
        /** Takes the relay parameters of [config]. */
        fun of(config: RunConfig): RelayParams =
            RelayParams(config.k, config.backoffMinMs, config.backoffMaxMs, config.jitterMaxMs)
    }
}
