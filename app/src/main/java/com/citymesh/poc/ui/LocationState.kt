package com.citymesh.poc.ui

/** Whether this phone can log its position in runs with `gpsLog` (SPEC §7.7). */
enum class LocationState {
    NO_PERMISSION,
    OFF,
    READY,
}
