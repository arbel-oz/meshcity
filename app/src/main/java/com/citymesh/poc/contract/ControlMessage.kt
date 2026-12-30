package com.citymesh.poc.contract

/** Content of a CONTROL payload. See SPEC §4.3. */
sealed interface ControlMessage {
    /**
     * Opens a run for joining (subtype 1), repeated until START.
     *
     * @property heardMask phones whose HELLO arrived; bit `(id − 1)`. They stop sending HELLO.
     * @property stoppedRunId last run the coordinator stopped, 0 = none; for phones that missed STOP.
     */
    data class Join(
        val heardMask: Int,
        val stoppedRunId: Int,
    ) : ControlMessage

    /** Stops the run of the packet's `runId` on every phone (subtype 3). */
    data object Stop : ControlMessage

    /** Asks for the RESULT pages still missing (subtype 4); one phone mask per page. */
    data class ResultRequest(
        val missingPage0: Int,
        val missingPage1: Int,
    ) : ControlMessage

    /** One phone's result (subtype 5); [result] holds the 8 origins of [page] (0 or 1). */
    data class Result(
        val page: Int,
        val result: RunResult,
    ) : ControlMessage

    /** Starts a run (subtype 2). [startAtMs] is on the coordinator's clock (SPEC §7.3). */
    data class Start(
        val startAtMs: Long,
        val config: RunConfig,
        val rosterMask: Int,
    ) : ControlMessage {
        /** Origin ids in the roster, ascending. */
        val rosterIds: List<Int>
            get() = (1..Constants.MAX_ORIGIN_ID).filter { rosterMask and (1 shl (it - 1)) != 0 }
    }
}
