package com.citymesh.poc.contract

/** Content of a HELLO payload. See SPEC §4.2. */
data class HelloInfo(
    val capabilities: Capabilities,
    val maxSetsObserved: Int,
    val appVersionCode: Int,
)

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

/** First reception of a HELLO or CONTROL, delivered by the engine to the run controller. */
sealed interface ReceivedControl {
    /** Run the packet belongs to. */
    val runId: Int

    /** Phone that created the packet. */
    val originId: Int

    /** A HELLO from [originId]. */
    data class Hello(
        override val runId: Int,
        override val originId: Int,
        val info: HelloInfo,
    ) : ReceivedControl

    /** A CONTROL from [originId] (the coordinator). */
    data class Control(
        override val runId: Int,
        override val originId: Int,
        val message: ControlMessage,
    ) : ReceivedControl
}
