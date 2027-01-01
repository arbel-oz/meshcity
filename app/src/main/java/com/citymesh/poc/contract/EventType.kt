package com.citymesh.poc.contract

/** CSV `event` column values. See SPEC §8.3. */
enum class EventType {
    SENT,
    RECEIVED,
    DUPLICATE,
    RELAYED,
    SUPPRESSED,
    RELAY_CANCELLED,
    DROPPED_TTL,
    DROPPED_RSSI,
    DROPPED_RUN,
    CORRUPT,
    BURST_START,
    BURST_END,
    ADV_ERROR,
    SCAN_ERROR,
    STATS,
    PHASE,
    REPEAT_HEARD,
    RESENT,
    RESEND_SKIPPED,
    LOCATION,
}
