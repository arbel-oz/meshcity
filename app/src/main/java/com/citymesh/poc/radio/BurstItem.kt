package com.citymesh.poc.radio

import com.citymesh.poc.contract.BurstParams
import com.citymesh.poc.contract.BurstTag

/** One queued burst: the packet bytes, how to advertise them, and the tag for the log. */
class BurstItem(
    val bytes: ByteArray,
    val params: BurstParams,
    val tag: BurstTag,
)
