package com.citymesh.poc.contract

/** Values stored on the phone, typed in Setup or kept by the app. Implemented in `service/` (SharedPreferences). */
interface DeviceSettings {
    /** This phone's originId (1..15), or null before Setup. */
    var originId: Int?

    /** This phone's name, shown in the coordinator's phone list. */
    var name: String

    /** Whether this phone is the coordinator. */
    var isCoordinator: Boolean

    /** Random u32 created at the first start of this installation. */
    val installId: Long

    /** Coordinator: a run that was opened and did not finish normally; 0 if none. */
    var openRunId: Int

    /** Highest runId this phone opened or took part in; 0 if none. */
    var lastRunId: Int
}
