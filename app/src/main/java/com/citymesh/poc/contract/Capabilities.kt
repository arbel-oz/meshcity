package com.citymesh.poc.contract

/**
 * What this phone's Bluetooth controller supports. Shown in Setup and sent in HELLO.
 * See SPEC §6.4 and §4.2.
 */
data class Capabilities(
    val hasExtendedAdvertising: Boolean,
    val has2mPhy: Boolean,
    val hasCodedPhy: Boolean,
    val maxAdvertisingDataLength: Int,
) {
    /** True if the phone can take part in a run. */
    val canParticipate: Boolean get() = hasExtendedAdvertising
}
