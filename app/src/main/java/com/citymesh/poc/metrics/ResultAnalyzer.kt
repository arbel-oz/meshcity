package com.citymesh.poc.metrics

import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.PairResult
import com.citymesh.poc.contract.RunResult
import com.citymesh.poc.contract.RunSummary

/** Combines the results of all phones into one [RunSummary] (SPEC §7.5). Pure logic. */
object ResultAnalyzer {
    /** Summary of run [runId] from the [results] that arrived, by originId. */
    fun summarize(
        runId: Int,
        start: ControlMessage.Start,
        results: Map<Int, RunResult>,
    ): RunSummary {
        val roster = start.rosterIds
        val clocks = clockErrors(results)
        val pairs =
            roster.flatMap { origin ->
                // A sender without a result was in the roster, so it was asked to send them all.
                val sent = results[origin]?.sent ?: start.config.messageCount
                results.keys.filter { it != origin }.sorted().map { receiver ->
                    val receiverResult = results.getValue(receiver)
                    pair(origin, receiver, sent, receiverResult, clocks)
                        .copy(distanceM = distanceM(results[origin], receiverResult))
                }
            }
        return RunSummary(
            runId = runId,
            config = start.config,
            rosterIds = roster,
            phoneResults = results,
            missingResultIds = roster - results.keys,
            pairs = pairs,
            worstP95Ms = pairs.mapNotNull { it.p95LatencyMs }.maxOrNull(),
        )
    }

    private fun distanceM(
        a: RunResult?,
        b: RunResult,
    ): Int? {
        val from = a?.position ?: return null
        return b.position?.let { from.distanceM(it) }
    }

    private fun pair(
        origin: Int,
        receiver: Int,
        sent: Int,
        result: RunResult,
        clocks: Map<Int, Clock>,
    ): PairResult {
        val from = result.origins[origin - 1]
        val a = clocks[origin]
        val b = clocks[receiver]
        val differenceMs = if (a != null && b != null && a.group == b.group) b.errorMs - a.errorMs else null

        fun latency(deltaMs: Int?): Long? =
            if (deltaMs == null ||
                differenceMs == null
            ) {
                null
            } else {
                deltaMs - differenceMs
            }
        return PairResult(origin, receiver, sent, from.received, latency(from.p50DeltaMs), latency(from.p95DeltaMs))
    }

    /** [errorMs] = this clock minus the clock of phone [group]; only comparable within a group. */
    private class Clock(
        val group: Int,
        val errorMs: Long,
        val uncertaintyMs: Long,
    )

    /**
     * Phones that hear each other directly give the difference of their clocks, like NTP. Others
     * are linked through the path with the smallest uncertainty (Dijkstra).
     */
    private fun clockErrors(results: Map<Int, RunResult>): Map<Int, Clock> {
        val done = mutableMapOf<Int, Clock>()
        for (root in results.keys.sorted()) {
            if (root in done) continue
            val open = mutableMapOf(root to Clock(root, 0, 0))
            while (open.isNotEmpty()) {
                val (id, clock) = open.minBy { it.value.uncertaintyMs }.toPair()
                open -= id
                done[id] = clock
                for (next in results.keys - done.keys) {
                    val there =
                        results
                            .getValue(next)
                            .origins[id - 1]
                            .minDirectDeltaMs
                            ?.toLong() ?: continue
                    val back =
                        results
                            .getValue(id)
                            .origins[next - 1]
                            .minDirectDeltaMs
                            ?.toLong() ?: continue
                    val uncertaintyMs = clock.uncertaintyMs + (there + back).coerceAtLeast(0)
                    if (uncertaintyMs >= (open[next]?.uncertaintyMs ?: Long.MAX_VALUE)) continue
                    open[next] = Clock(root, clock.errorMs + (there - back) / 2, uncertaintyMs)
                }
            }
        }
        return done
    }
}
