package com.citymesh.poc.contract

import kotlinx.coroutines.flow.StateFlow

/** Run lifecycle used by the UI. Implemented in `run/`. See SPEC §7. */
interface RunControllerApi {
    /** Current state, for the UI. */
    val state: StateFlow<RunState>

    /** Switches this phone's coordinator role (only in IDLE). */
    fun setCoordinator(enabled: Boolean)

    /** Whether this phone answers JOIN. */
    fun setReady(ready: Boolean)

    /** Coordinator only: opens a new run with [config] (sends JOIN). */
    fun newRun(config: RunConfig)

    /** Called by the engine for HELLO/CONTROL receptions. */
    fun onControlReceived(received: ReceivedControl)
}
