package com.citymesh.poc.contract

/** Values stored on the phone. Implemented in `service/` (SharedPreferences). */
interface DeviceSettings {
    /** This phone's originId (1..15), or null before Setup. */
    var originId: Int?

    /** Last runId this phone opened as coordinator; 0 if none. */
    var lastRunId: Int
}
