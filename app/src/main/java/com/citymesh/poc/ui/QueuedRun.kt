package com.citymesh.poc.ui

import com.citymesh.poc.contract.RunConfig

/** One entry of the coordinator's run queue: [config] is run [repeats] times. */
data class QueuedRun(
    val config: RunConfig,
    val repeats: Int,
)
