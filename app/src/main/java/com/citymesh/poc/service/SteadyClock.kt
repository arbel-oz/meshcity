package com.citymesh.poc.service

import android.os.SystemClock
import com.citymesh.poc.contract.Clock

/**
 * Wall-clock time that never jumps: the wall clock when this object was created plus the time
 * since then. Android may correct the wall clock during a run, which would move start times and
 * latencies. See SPEC §7.3.
 */
class SteadyClock : Clock {
    private val bootWallMs = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    override fun nowMs(): Long = bootWallMs + SystemClock.elapsedRealtime()
}
