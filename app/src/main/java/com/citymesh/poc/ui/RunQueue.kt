package com.citymesh.poc.ui

import com.citymesh.poc.contract.RunConfig

/** One entry of the coordinator's run queue: [config] is run [repeats] times. */
data class QueuedRun(
    val config: RunConfig,
    val repeats: Int,
)

/** Pure helpers for the run queue shown on the Run screen. */
object RunQueue {
    /** Allowed repeats of one entry. */
    val REPEATS: IntRange = 1..20

    /** Every run in order, repeats included. */
    fun expand(queue: List<QueuedRun>): List<RunConfig> = queue.flatMap { run -> List(run.repeats) { run.config } }

    /** The parameters of [config] that differ from the defaults, e.g. `k=3 burstMs=1000`. */
    fun describe(config: RunConfig): String {
        val defaults = values(RunConfig.DEFAULT)
        return values(config)
            .filter { (key, value) -> defaults[key] != value }
            .map { (key, value) -> "$key=$value" }
            .joinToString(" ")
    }

    private fun values(config: RunConfig): Map<String, String> =
        ConfigForm.fromConfig(config) +
            mapOf("secondaryPhy" to config.secondaryPhy.label, "txPower" to config.txPower.name)
}
