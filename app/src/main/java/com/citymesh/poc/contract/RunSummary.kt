package com.citymesh.poc.contract

/**
 * A run's combined result on the coordinator (SPEC §7.5).
 *
 * @property phoneResults results that arrived, by originId.
 * @property missingResultIds roster phones whose result did not arrive; they count as senders only.
 * @property worstP95Ms highest p95 latency of any pair. The run's overall p95 is never above it.
 */
data class RunSummary(
    val runId: Int,
    val config: RunConfig,
    val rosterIds: List<Int>,
    val phoneResults: Map<Int, RunResult>,
    val missingResultIds: List<Int>,
    val pairs: List<PairResult>,
    val worstP95Ms: Long?,
) {
    /** Percent of expected deliveries that arrived, or null without any. */
    val deliveryPct: Double?
        get() {
            val expected = pairs.sumOf { it.sent }
            return if (expected == 0) null else 100.0 * pairs.sumOf { it.received } / expected
        }

    /** Transmissions per message, from the phones whose result arrived. */
    val txPerMessage: Double?
        get() {
            val sent = phoneResults.values.sumOf { it.sent }
            return if (sent == 0) null else 1 + phoneResults.values.sumOf { it.relayed + it.resent }.toDouble() / sent
        }
}
