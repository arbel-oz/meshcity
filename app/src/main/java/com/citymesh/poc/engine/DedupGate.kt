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

    /** Forgets every key. Called at ARMED for DATA (SPEC §7.1). */
    fun clear() {
        seen.evictAll()
    }
}
