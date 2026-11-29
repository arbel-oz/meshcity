package com.citymesh.poc.engine

import androidx.collection.LruCache
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.PacketKey

/** Remembers packet keys `(type, runId, originId, seq)` already received. See SPEC §3, §5.1. */
class DedupGate(
    capacity: Int = Constants.DEDUP_CAPACITY,
) {
    private val seen = LruCache<PacketKey, Unit>(capacity)

    /** Returns true if [key] was seen before; otherwise remembers it and returns false. */
    fun checkAndRemember(key: PacketKey): Boolean {
        if (seen[key] != null) return true
        seen.put(key, Unit)
        return false
    }

    /**
     * Forgets every key of a run other than [runId]. Called at ARMED; keys of the new run are
     * kept so the START that armed this phone is not received and relayed a second time.
     */
    fun keepOnlyRun(runId: Int) {
        seen.snapshot().keys.filter { it.runId != runId }.forEach { seen.remove(it) }
    }
}
