package com.citymesh.poc.run

/**
 * One SNTP exchange, all in ms: [t0] request sent (local), [t1] server receive, [t2] server
 * transmit, [t3] reply received (local). See SPEC §7.3.
 */
data class SntpSample(
    val t0: Long,
    val t1: Long,
    val t2: Long,
    val t3: Long,
) {
    /** `((t1 − t0) + (t2 − t3)) / 2`: add to local time to get server time. */
    val offsetMs: Long get() = ((t1 - t0) + (t2 - t3)) / 2

    /** Round-trip time without the server's processing time. */
    val roundTripMs: Long get() = (t3 - t0) - (t2 - t1)
}
