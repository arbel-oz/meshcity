package com.citymesh.poc.contract

/** Content of a CONTROL payload. See SPEC §4.3. */
sealed interface ControlMessage {
    /** Opens a run for joining (subtype 1). */
    data object Join : ControlMessage

    /** Starts a run (subtype 2). [startAtMs] is corrected time (SPEC §7.3). */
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
