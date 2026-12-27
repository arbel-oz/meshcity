package com.citymesh.poc.engine

import com.citymesh.poc.contract.Packet

/**
 * A queued relay copy to remove from the radio queue; [heard] = heardFrom.size, including the
 * first sender. See SPEC §5.4.
 */
data class QueuedRelay(
    val copy: Packet,
    val heard: Int,
)
