package com.citymesh.poc.metrics

import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.LiveCounters
import com.citymesh.poc.contract.LiveStatsApi
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.RunPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Counters for the Run screen, derived from the event stream. Counts DATA only; resets when a run
 * is armed (PHASE ARMED). Safe to call from any thread (atomic [MutableStateFlow.update]).
 */
class LiveStats :
    EventSink,
    LiveStatsApi {
    private val state = MutableStateFlow(LiveCounters())

    override val counters: StateFlow<LiveCounters> = state.asStateFlow()

    override fun log(event: MeshEvent) {
        if (event.event == EventType.PHASE && event.detail == RunPhase.ARMED.name) {
            state.value = LiveCounters()
            return
        }
        val isData = event.type == PacketType.DATA
        state.update { c ->
            when (event.event) {
                EventType.SENT -> c.copy(sent = c.sent + 1, queueDepth = event.queueDepth ?: c.queueDepth)
                EventType.RECEIVED -> if (isData) c.copy(uniqueReceived = c.uniqueReceived + 1) else c
                EventType.DUPLICATE -> if (isData) c.copy(duplicates = c.duplicates + 1) else c
                EventType.RELAYED ->
                    if (isData) c.copy(relayed = c.relayed + 1, queueDepth = event.queueDepth ?: c.queueDepth) else c
                EventType.SUPPRESSED -> if (isData) c.copy(suppressed = c.suppressed + 1) else c
                EventType.RELAY_CANCELLED ->
                    if (isData) c.copy(relayed = c.relayed - 1, suppressed = c.suppressed + 1) else c
                EventType.CORRUPT -> c.copy(corrupt = c.corrupt + 1)
                EventType.ADV_ERROR -> c.copy(advErrors = c.advErrors + 1)
                EventType.STATS -> c.copy(queueDepth = event.queueDepth ?: c.queueDepth)
                else -> c
            }
        }
    }
}
