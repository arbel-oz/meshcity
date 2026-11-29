package com.citymesh.poc.packet

import java.nio.ByteBuffer

/** Payload length of HELLO and CONTROL packets: 220 − 19 (SPEC §4.2, §4.3). */
internal const val FIXED_PAYLOAD_LENGTH: Int = 201

/** Largest value of an unsigned 48-bit field. */
internal const val U48_MAX: Long = (1L shl 48) - 1

/** Writes [value] as an unsigned 48-bit big-endian integer. */
internal fun ByteBuffer.putU48(value: Long) {
    require(value in 0..U48_MAX) { "u48 out of range: $value" }
    for (shift in 40 downTo 0 step 8) put((value ushr shift).toByte())
}

/** Reads an unsigned 48-bit big-endian integer. */
internal fun ByteBuffer.getU48(): Long {
    var value = 0L
    repeat(6) { value = (value shl 8) or (get().toLong() and 0xFF) }
    return value
}

/** Reads an unsigned byte. */
internal fun ByteBuffer.getU8(): Int = get().toInt() and 0xFF

/** Reads an unsigned 16-bit integer. */
internal fun ByteBuffer.getU16(): Int = short.toInt() and 0xFFFF

/** Reads an unsigned 32-bit integer. */
internal fun ByteBuffer.getU32(): Long = int.toLong() and 0xFFFF_FFFFL

/** Writes an unsigned byte after checking its range. */
internal fun ByteBuffer.putU8(value: Int) {
    require(value in 0..0xFF) { "u8 out of range: $value" }
    put(value.toByte())
}

/** Writes an unsigned 16-bit integer after checking its range. */
internal fun ByteBuffer.putU16(value: Int) {
    require(value in 0..0xFFFF) { "u16 out of range: $value" }
    putShort(value.toShort())
}

/** Writes an unsigned 32-bit integer after checking its range. */
internal fun ByteBuffer.putU32(value: Long) {
    require(value in 0..0xFFFF_FFFFL) { "u32 out of range: $value" }
    putInt(value.toInt())
}
