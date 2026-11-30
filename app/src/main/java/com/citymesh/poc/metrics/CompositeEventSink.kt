package com.citymesh.poc.metrics

import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.MeshEvent

/** Forwards every event to all [sinks] (the CSV logger and the live counters). */
class CompositeEventSink(
    private vararg val sinks: EventSink,
) : EventSink {
    override fun log(event: MeshEvent) {
        sinks.forEach { it.log(event) }
    }
}
