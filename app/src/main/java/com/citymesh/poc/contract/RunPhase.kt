package com.citymesh.poc.contract

/** Run phases. See SPEC §7.1. The order is the `phase` code in HELLO (SPEC §4.2). */
enum class RunPhase {
    IDLE,
    JOIN,
    ARMED,
    RUNNING,
    GRACE,
    DONE,
}
