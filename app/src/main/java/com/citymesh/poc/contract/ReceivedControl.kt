package com.citymesh.poc.contract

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

    /**
     * A CONTROL from [originId] (the coordinator), created at [sentAt] on its clock and received at
     * [receivedAtMs] on ours.
     */
    data class Control(
        override val runId: Int,
        override val originId: Int,
        val message: ControlMessage,
        val sentAt: Long,
        val receivedAtMs: Long,
    ) : ReceivedControl
}
