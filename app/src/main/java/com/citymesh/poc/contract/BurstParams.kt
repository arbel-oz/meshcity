package com.citymesh.poc.contract

/** Advertising parameters of one burst. See SPEC §6.1. */
data class BurstParams(
    val burstMs: Int,
    val secondaryPhy: SecondaryPhy,
    val txPower: TxPower,
)
