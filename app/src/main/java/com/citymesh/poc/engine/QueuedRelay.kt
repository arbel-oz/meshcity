package com.citymesh.poc.engine

import com.citymesh.poc.contract.Packet

/** A relay copy in the radio queue that has heard `k` other phones; [heard] includes the first sender. */
data class QueuedRelay(
    val copy: Packet,
    val heard: Int,
)
