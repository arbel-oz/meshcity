package com.citymesh.poc.contract

/**
 * What the run controller can ask of the engine. Implemented in `engine/`. All calls are
 * non-blocking; they post to the engine's event loop. See SPEC §5 and §7.
 *
 * The engine assigns `seq` for HELLO and CONTROL itself (per run, per type, from 1, SPEC §3);
 * DATA `seq` comes from the caller.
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

    /**
     * Builds and enqueues a HELLO for [runId]. The engine fills [HelloInfo] itself from the
     * radio's capabilities and current advertising-set limit.
     */
    fun sendHello(runId: Int)

    /** Builds and enqueues a CONTROL for [runId]. */
    fun sendControl(
        runId: Int,
        message: ControlMessage,
    )

    /** Receives the first reception of every HELLO and CONTROL from other phones. */
    fun setControlListener(listener: (ReceivedControl) -> Unit)
}
