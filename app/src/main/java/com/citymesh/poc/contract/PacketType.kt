package com.citymesh.poc.contract

/** Packet `type` byte. See SPEC §3. */
enum class PacketType(
    val code: Int,
) {
    DATA(1),
    HELLO(2),
    CONTROL(3),
    CHAT(4),
    ;

    companion object {
        /** Returns the type for [code], or null if the code is unknown (CORRUPT). */
        fun fromCode(code: Int): PacketType? = entries.firstOrNull { it.code == code }
    }
}
