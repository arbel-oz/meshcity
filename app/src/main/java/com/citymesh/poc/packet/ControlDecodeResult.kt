package com.citymesh.poc.packet

import com.citymesh.poc.contract.ControlMessage

/** Outcome of [ControlPayload.decode]. */
sealed interface ControlDecodeResult {
    /** A valid CONTROL message. */
    data class Ok(
        val message: ControlMessage,
    ) : ControlDecodeResult

    /** Invalid payload; [reason] contains no commas. */
    data class Error(
        val reason: String,
    ) : ControlDecodeResult
}
