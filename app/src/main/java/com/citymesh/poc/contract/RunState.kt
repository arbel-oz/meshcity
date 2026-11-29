package com.citymesh.poc.contract

/**
 * What the UI shows about the current run.
 *
 * @property isReady whether this phone answers JOIN (the Run screen's Ready switch).
 * @property rosterIds participants of the current run, ascending; empty before START.
 * @property clockOffsetMs SNTP offset measured at JOIN; null if unknown (SPEC §7.3).
 */
data class RunState(
    val phase: RunPhase = RunPhase.IDLE,
    val runId: Int? = null,
    val isCoordinator: Boolean = false,
    val isReady: Boolean = true,
    val rosterIds: List<Int> = emptyList(),
    val config: RunConfig? = null,
    val clockOffsetMs: Long? = null,
)
