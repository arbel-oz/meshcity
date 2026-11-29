package com.citymesh.poc.contract

/** Advertising parameters of one burst. See SPEC §6.1. */
data class BurstParams(
    val burstMs: Int,
    val secondaryPhy: SecondaryPhy,
    val txPower: TxPower,
)

/** Identifies a burst in BURST_START / BURST_END events. */
data class BurstTag(
    val type: PacketType,
    val originId: Int,
    val seq: Long,
)

/** Called for every received advertisement carrying our Service Data. */
fun interface ReceiveListener {
    /** [bytes] = the Service Data of UUID 0xFFF0; [atMs] = local wall-clock time. */
    fun onReceive(
        bytes: ByteArray,
        rssiDbm: Int,
        atMs: Long,
    )
}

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

    /** Starts scanning; [listener] is called from a Bluetooth thread and must only post. */
    fun start(listener: ReceiveListener)

    /** Queues one burst of [bytes]. Never blocks. */
    fun enqueue(
        bytes: ByteArray,
        params: BurstParams,
        tag: BurstTag,
    )

    /** Stops scanning and all bursts, and clears the queue. */
    fun stop()
}
