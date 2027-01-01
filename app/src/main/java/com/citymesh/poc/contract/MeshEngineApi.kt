package com.citymesh.poc.contract

/**
 * What the run controller can ask of the engine. Implemented in `engine/`. All calls are
 * non-blocking; they post to the engine's event loop. See SPEC §5 and §7.
 *
 * The engine assigns `seq` for HELLO and CONTROL itself (per type, across runs, SPEC §3);
 * DATA `seq` comes from the caller.
 */
interface MeshEngineApi {
    /** At ARMED: drop waiting DATA, clear the DATA duplicate filter and use [config] for DATA, relays and gates. */
    fun beginRun(
        runId: Int,
        config: RunConfig,
    )

    /** At DONE: return to [RunConfig.DEFAULT]; waiting DATA is dropped and DATA is not accepted. */
    fun endRun()

    /** Builds DATA `(myId, seq)` for [runId], enqueues it and logs SENT. */
    fun sendData(
        runId: Int,
        seq: Long,
    )

    /**
     * Builds and enqueues a HELLO for [runId] (0 = no run) with [status]. The engine fills [HelloInfo] itself from the
     * radio's capabilities and current advertising-set limit.
     */
    fun sendHello(
        runId: Int,
        status: HelloStatus,
    )

    /** Builds and enqueues a CONTROL for [runId]. */
    fun sendControl(
        runId: Int,
        message: ControlMessage,
    )

    /** Builds and enqueues a CHAT message; it is not part of any run. See SPEC §5.5. */
    fun sendChat(content: ChatContent)

    /** Receives chat messages and relays of our own packets. */
    fun setChatListener(listener: (ReceivedChat) -> Unit)

    /**
     * Receives the first reception of every HELLO and CONTROL from other phones, and every HELLO
     * that carries our own originId (to find a second phone with the same number).
     */
    fun setControlListener(listener: (ReceivedControl) -> Unit)
}
