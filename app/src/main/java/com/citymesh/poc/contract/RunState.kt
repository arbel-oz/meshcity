package com.citymesh.poc.contract

/**
 * What the UI shows about the current run and, on the coordinator, the phones and the run queue.
 *
 * @property rosterIds participants of the current run, ascending; empty before START.
 * @property clockOffsetMs SNTP offset measured at JOIN; null if unknown (SPEC §7.3).
 * @property phones coordinator only: every phone heard, ascending by originId.
 * @property waitingForIds coordinator in JOIN: expected phones that have not answered yet.
 * @property isSessionActive coordinator: a queue of runs is being worked through.
 * @property currentRunIndex 1-based position in the queue; 0 outside a session.
 * @property totalRuns runs in the queue; 0 outside a session.
 * @property isCollectingResults coordinator: the run is over and phones are sending their results.
 * @property lastSummary coordinator: combined result of the last finished run.
 * @property isOtherRunActive a run this phone is not part of is on, so it must not add traffic (SPEC §5.5).
 * @property hasOwnNumberConflict another phone uses this phone's originId.
 */
data class RunState(
    val phase: RunPhase = RunPhase.IDLE,
    val runId: Int? = null,
    val isCoordinator: Boolean = false,
    val rosterIds: List<Int> = emptyList(),
    val config: RunConfig? = null,
    val clockOffsetMs: Long? = null,
    val phones: List<PhoneStatus> = emptyList(),
    val waitingForIds: List<Int> = emptyList(),
    val isSessionActive: Boolean = false,
    val currentRunIndex: Int = 0,
    val totalRuns: Int = 0,
    val isCollectingResults: Boolean = false,
    val lastSummary: RunSummary? = null,
    val isOtherRunActive: Boolean = false,
    val hasOwnNumberConflict: Boolean = false,
)
