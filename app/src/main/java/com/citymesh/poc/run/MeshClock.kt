package com.citymesh.poc.run

/**
 * Converts the coordinator's clock to ours without internet (SPEC §7.3). Every JOIN and START
 * gives `receivedAtMs − sentAt` = clock difference + delivery time; the smallest value has the
 * shortest delivery time, so it is the best estimate.
 */
class MeshClock {
    private var runId: Int? = null
    private var minDeltaMs: Long? = null

    /** Adds one CONTROL reception of [runId]; a new run starts from scratch. */
    fun onControl(
        runId: Int,
        sentAt: Long,
        receivedAtMs: Long,
    ) {
        if (runId != this.runId) {
            this.runId = runId
            minDeltaMs = null
        }
        val deltaMs = receivedAtMs - sentAt
        minDeltaMs = minOf(minDeltaMs ?: deltaMs, deltaMs)
    }

    /** [coordinatorMs] on our own clock. */
    fun toLocalMs(coordinatorMs: Long): Long = coordinatorMs + (minDeltaMs ?: 0)
}
