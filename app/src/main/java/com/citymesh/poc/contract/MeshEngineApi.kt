package com.citymesh.poc.contract

/**
 * What the run controller can ask of the engine. Implemented in `engine/`. All calls are
 * non-blocking; they post to the engine's event loop. See SPEC §5 and §7.
 */
interface MeshEngineApi {
    /** At ARMED: clear the duplicate filter and use [config] for DATA, relays and gates. */
    fun beginRun(
        runId: Int,
        config: RunConfig,
    )

    /** At DONE: return to [RunConfig.DEFAULT]; DATA is no longer accepted. */
    fun endRun()

    /** Builds DATA `(myId, seq)` for [runId], enqueues it and logs SENT. */
    fun sendData(
        runId: Int,
        seq: Long,
    )

    /** Builds and enqueues a HELLO for [runId]. */
    fun sendHello(
        runId: Int,
        hello: HelloInfo,
    )

    /** Builds and enqueues a CONTROL for [runId]. */
    fun sendControl(
        runId: Int,
        message: ControlMessage,
    )

    /** Receives the first reception of every HELLO and CONTROL from other phones. */
    fun setControlListener(listener: (ReceivedControl) -> Unit)
}
