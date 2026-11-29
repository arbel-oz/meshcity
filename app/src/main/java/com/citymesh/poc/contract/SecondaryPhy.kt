package com.citymesh.poc.contract

/**
 * Secondary PHY of a burst. [code] is the START byte value (SPEC §4.3); [label] is the CSV
 * value (SPEC §8.1).
 */
enum class SecondaryPhy(
    val code: Int,
    val label: String,
) {
    PHY_1M(1, "1M"),
    PHY_2M(2, "2M"),
    PHY_CODED(3, "CODED"),
    ;

    companion object {
        /** Returns the PHY for [code], or null if unknown. */
        fun fromCode(code: Int): SecondaryPhy? = entries.firstOrNull { it.code == code }
    }
}
