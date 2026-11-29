package com.citymesh.poc.packet

/**
 * The deterministic DATA payload: `p[i] = (originId * 131 + seq * 31 + i * 7) mod 256`.
 * The receiver recomputes it to detect corruption. See SPEC §4.1.
 */
object PayloadPattern {
    /** Returns the [length]-byte payload for `(originId, seq)`. */
    fun fill(
        originId: Int,
        seq: Long,
        length: Int,
    ): ByteArray = ByteArray(length) { i -> byteAt(originId, seq, i) }

    /** True if [payload] is exactly the pattern for `(originId, seq)`. */
    fun matches(
        originId: Int,
        seq: Long,
        payload: ByteArray,
    ): Boolean = payload.indices.all { i -> payload[i] == byteAt(originId, seq, i) }

    private fun byteAt(
        originId: Int,
        seq: Long,
        index: Int,
    ): Byte = ((originId.toLong() * 131 + seq * 31 + index.toLong() * 7) and 0xFF).toByte()
}
