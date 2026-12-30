package com.citymesh.poc.contract

import kotlinx.coroutines.flow.StateFlow

/** Run lifecycle used by the UI. Implemented in `run/`. See SPEC §7. */
interface RunControllerApi {
    /** Current state, for the UI. */
    val state: StateFlow<RunState>

    /** Switches this phone's coordinator role (only in IDLE); stored on the phone. */
    fun setCoordinator(enabled: Boolean)

    /** Coordinator only: whether runs wait for and include phone [originId]. */
    fun setExpected(
        originId: Int,
        expected: Boolean,
    )

    /** Coordinator only: runs [configs] one after the other on all expected phones (SPEC §7.4). */
    fun startRuns(configs: List<RunConfig>)

    /** Coordinator in JOIN: start without the phones that have not answered. */
    fun startWithoutMissing()

    /** Coordinator only: stops the current run on every phone and drops the rest of the queue. */
    fun stopRuns()

    /** Called by the engine for HELLO/CONTROL receptions. */
    fun onControlReceived(received: ReceivedControl)
}
