package com.citymesh.poc.ui

/** Signal strength in words; rough limits, for display only. */
enum class SignalLevel {
    STRONG,
    MEDIUM,
    WEAK,
    ;

    companion object {
        /** The level of [rssiDbm], or null without a measurement. */
        fun of(rssiDbm: Int?): SignalLevel? =
            when {
                rssiDbm == null -> null
                rssiDbm >= -65 -> STRONG
                rssiDbm >= -80 -> MEDIUM
                else -> WEAK
            }
    }
}
