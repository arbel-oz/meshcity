package com.citymesh.poc.contract

/**
 * What a phone tells the coordinator about itself in HELLO (SPEC §4.2).
 *
 * @property batteryPct 0–100, or null if unknown.
 * @property lastRunId highest run this phone knows; the coordinator numbers runs above it.
 * @property installId random id of this installation; finds two phones with the same originId.
 * @property name the name typed in Setup.
 */
data class HelloStatus(
    val phase: RunPhase,
    val batteryPct: Int?,
    val lastRunId: Int,
    val installId: Long,
    val name: String,
)
