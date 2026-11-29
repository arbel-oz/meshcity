package com.citymesh.poc.contract

/** Run phases. See SPEC §7.1. */
enum class RunPhase {
    IDLE,
    JOIN,
    ARMED,
    RUNNING,
    GRACE,
    DONE,
}
