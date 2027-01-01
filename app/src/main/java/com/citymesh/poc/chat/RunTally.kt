package com.citymesh.poc.chat

/** Test messages this phone [sent] and [received] in one run; [relayed] of those came through other phones. */
data class RunTally(
    val sent: Int = 0,
    val received: Int = 0,
    val relayed: Int = 0,
) {
    /** Counts one more message. */
    fun plus(
        isMine: Boolean,
        hops: Int,
    ): RunTally =
        when {
            isMine -> copy(sent = sent + 1)
            hops > 0 -> copy(received = received + 1, relayed = relayed + 1)
            else -> copy(received = received + 1)
        }
}
