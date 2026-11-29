package com.citymesh.poc.contract

/** Advertising TX power level. [code] is the START byte value. See SPEC §4.3. */
enum class TxPower(
    val code: Int,
) {
    ULTRA_LOW(0),
    LOW(1),
    MEDIUM(2),
    HIGH(3),
    ;

    companion object {
        /** Returns the level for [code], or null if unknown. */
        fun fromCode(code: Int): TxPower? = entries.firstOrNull { it.code == code }
    }
}
