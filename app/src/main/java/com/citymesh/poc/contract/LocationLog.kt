package com.citymesh.poc.contract

/**
 * Logs this phone's position as LOCATION events. Implemented in `service/`, called by `run/` when
 * `gpsLog` is on. Calls never block. See SPEC §7.7.
 */
interface LocationLog {
    /** Starts logging; does nothing if it is already on. */
    fun start()

    /** Stops logging and switches location off. */
    fun stop()
}
