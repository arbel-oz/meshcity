package com.citymesh.poc.metrics

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.GeoPosition
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.OriginResult
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunResult
import com.citymesh.poc.contract.RunResultSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Builds this phone's [RunResult] from the event stream; starts over at PHASE ARMED. [log] never
 * blocks: one coroutine in [scope] reads the events, so no state is shared between threads.
 */
class ResultCollector(
    scope: CoroutineScope,
) : EventSink,
    RunResultSource {
    private sealed interface Command {
        class Event(
            val event: MeshEvent,
        ) : Command

        class Snapshot(
            val answer: CompletableDeferred<RunResult>,
        ) : Command
    }

    private class Origin {
        var received = 0
        val deltasMs = mutableListOf<Int>()
        var minDirectMs: Int? = null
    }

    private val commands = Channel<Command>(Channel.UNLIMITED)
    private val counts = mutableMapOf<EventType, Int>()
    private val origins = mutableMapOf<Int, Origin>()
    private var maxQueueDepth = 0
    private var bestPosition: GeoPosition? = null

    init {
        scope.launch {
            for (command in commands) {
                when (command) {
                    is Command.Event -> onEvent(command.event)
                    is Command.Snapshot -> command.answer.complete(result())
                }
            }
        }
    }

    override fun log(event: MeshEvent) {
        commands.trySend(Command.Event(event))
    }

    override suspend fun snapshot(): RunResult {
        val answer = CompletableDeferred<RunResult>()
        commands.send(Command.Snapshot(answer))
        return answer.await()
    }

    private fun onEvent(event: MeshEvent) {
        if (event.event == EventType.PHASE && event.detail == RunPhase.ARMED.name) {
            counts.clear()
            origins.clear()
            maxQueueDepth = 0
            bestPosition = null
            return
        }
        maxQueueDepth = maxOf(maxQueueDepth, event.queueDepth ?: 0)
        if (event.type != null && event.type != PacketType.DATA) return
        counts[event.event] = count(event.event) + 1
        if (event.event == EventType.RECEIVED) onReceived(event)
        if (event.event == EventType.LOCATION) onLocation(event)
    }

    private fun onReceived(event: MeshEvent) {
        val origin = origins.getOrPut(event.originId ?: return) { Origin() }
        origin.received++
        val exactDeltaMs = event.localTsMs - (event.sentAt ?: return)
        // Does not fit the packet: one of the clocks is weeks off. Unknown is better than a wrong value.
        if (exactDeltaMs !in -MAX_DELTA_MS..MAX_DELTA_MS) return
        val deltaMs = exactDeltaMs.toInt()
        origin.deltasMs += deltaMs
        if (event.hops == 0) origin.minDirectMs = minOf(origin.minDirectMs ?: deltaMs, deltaMs)
    }

    private fun onLocation(event: MeshEvent) {
        val position = GeoPosition.parse(event.detail.orEmpty()) ?: return
        bestPosition = bestPosition?.takeIf { it.accuracyM <= position.accuracyM } ?: position
    }

    private fun count(type: EventType): Int = counts[type] ?: 0

    private fun result(): RunResult {
        val cancelled = count(EventType.RELAY_CANCELLED)
        return RunResult(
            sent = count(EventType.SENT),
            relayed = (count(EventType.RELAYED) - cancelled).coerceAtLeast(0),
            suppressed = count(EventType.SUPPRESSED) + cancelled,
            maxQueueDepth = maxQueueDepth,
            advErrors = count(EventType.ADV_ERROR),
            scanErrors = count(EventType.SCAN_ERROR),
            corrupt = count(EventType.CORRUPT),
            origins = (1..Constants.MAX_ORIGIN_ID).map { id -> origins[id]?.let(::originResult) ?: OriginResult() },
            resent = count(EventType.RESENT),
            position = bestPosition,
        )
    }

    private fun originResult(origin: Origin): OriginResult {
        val sorted = origin.deltasMs.sorted()
        return OriginResult(origin.received, origin.minDirectMs, percentile(sorted, 50), percentile(sorted, 95))
    }

    // Nearest rank: the smallest value with at least [percent] % of the values at or below it.
    private fun percentile(
        sorted: List<Int>,
        percent: Int,
    ): Int? = sorted.getOrNull((sorted.size * percent + 99) / 100 - 1)

    private companion object {
        const val MAX_DELTA_MS = Int.MAX_VALUE - 1L
    }
}
