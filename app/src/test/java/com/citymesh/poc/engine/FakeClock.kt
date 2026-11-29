package com.citymesh.poc.engine

import com.citymesh.poc.contract.Clock

/** Clock that returns a fixed time. */
class FakeClock(
    var nowMs: Long = 1_764_441_600_000,
) : Clock {
    override fun nowMs(): Long = nowMs
}
