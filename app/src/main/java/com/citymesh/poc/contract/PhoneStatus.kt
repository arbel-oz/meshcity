package com.citymesh.poc.contract

/**
 * One line of the coordinator's phone list (SPEC §7.4).
 *
 * @property isExpected whether the coordinator waits for this phone and puts it in the roster.
 * @property isMissing not heard for [Constants.PHONE_MISSING_SEC] outside a run.
 * @property hasNumberConflict two phones use this originId.
 * @property hasOtherVersion the phone runs another app build than the coordinator.
 */
data class PhoneStatus(
    val originId: Int,
    val name: String,
    val batteryPct: Int?,
    val isExpected: Boolean,
    val isMissing: Boolean,
    val hasNumberConflict: Boolean,
    val hasOtherVersion: Boolean,
) {
    /** True if a run with this phone must not start. */
    val isBlocking: Boolean get() = isExpected && (hasNumberConflict || hasOtherVersion)
}
