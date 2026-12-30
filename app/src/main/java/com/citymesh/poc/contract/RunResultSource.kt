package com.citymesh.poc.contract

/** Collects this phone's [RunResult] from the event stream. Implemented in `metrics/`. */
fun interface RunResultSource {
    /** The result since the last PHASE ARMED, including every event logged before this call. */
    suspend fun snapshot(): RunResult
}
