package com.citymesh.poc.packet

import com.citymesh.poc.contract.Packet

/** Outcome of [PacketCodec.decode]. Failures are values, not exceptions (CONVENTIONS §2.3). */
sealed interface DecodeResult {
    /** A valid packet. */
    data class Ok(
        val packet: Packet,
    ) : DecodeResult

    /** A CORRUPT packet; [reason] goes to the log `detail` and contains no commas. */
    data class Error(
        val reason: String,
    ) : DecodeResult
}
