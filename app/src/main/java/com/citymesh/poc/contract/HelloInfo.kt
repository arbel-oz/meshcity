package com.citymesh.poc.contract

/**
 * Content of a HELLO payload. See SPEC §4.2. Built by the engine from the radio's
 * capabilities and the current advertising-set limit.
 */
data class HelloInfo(
    val capabilities: Capabilities,
    val maxSetsObserved: Int,
    val appVersionCode: Int,
    val status: HelloStatus,
)
