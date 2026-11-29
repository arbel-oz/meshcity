package com.citymesh.poc.contract

/** Receives every measurement event. Implemented in `metrics/`. Must not block. */
fun interface EventSink {
    /** Records [event]. */
    fun log(event: MeshEvent)
}
