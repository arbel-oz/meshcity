package com.citymesh.poc.engine

import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent

/** Sink that keeps every event. */
class RecordingSink : EventSink {
    val events = mutableListOf<MeshEvent>()

    override fun log(event: MeshEvent) {
        events += event
    }

    fun ofType(type: EventType): List<MeshEvent> = events.filter { it.event == type }
}
