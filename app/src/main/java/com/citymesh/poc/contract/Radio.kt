package com.citymesh.poc.contract

/**
 * The BLE layer: burst queue, advertiser and scanner. Implemented in `radio/`, used only by
 * `engine/`. Logs BURST_START, BURST_END, ADV_ERROR and SCAN_ERROR itself. See SPEC §6.
 */
interface Radio {
    /** What the controller supports. */
    val capabilities: Capabilities

    /** Bursts waiting in the queue, not counting running ones. */
    val queueDepth: Int

    /** Bursts currently advertising. */
    val activeBursts: Int

    /** Current limit of concurrent advertising sets (SPEC §6.2). */
    val maxSets: Int

    /**
     * Starts scanning. [listener] is called from a Bluetooth thread, [onBurstStarted] from the
     * radio's thread whenever a burst is on air (SPEC §5.6); both must only post.
     */
    fun start(
        listener: ReceiveListener,
        onBurstStarted: (BurstTag) -> Unit,
    )

    /** Queues one burst of [bytes]. Never blocks. */
    fun enqueue(
        bytes: ByteArray,
        params: BurstParams,
        tag: BurstTag,
    )

    /**
     * Removes the waiting burst with [tag] if it has not started yet. [onResult] gets true if it
     * was removed; it is called from the radio's thread and must only post. After [stop] it may
     * never be called. See SPEC §6.2.
     */
    fun cancel(
        tag: BurstTag,
        onResult: (removed: Boolean) -> Unit,
    )

    /** Removes every waiting DATA burst; HELLO and CONTROL stay. See SPEC §6.2. */
    fun clearData()

    /** [clearData], and tries [Constants.MAX_SETS_START] sets again. Called when a run begins. */
    fun resetForRun()

    /** Stops scanning and all bursts, and clears the queue. */
    fun stop()
}
