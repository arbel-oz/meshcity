package com.citymesh.poc.contract

/** What the engine tells the chat room. See SPEC §5.5. */
sealed interface ReceivedChat {
    /**
     * A chat message, once per message: from another phone, or our own when it was enqueued.
     *
     * @property rssiDbm signal of the first copy; null for our own message.
     */
    data class Message(
        val originId: Int,
        val seq: Long,
        val content: ChatContent,
        val hops: Int,
        val rssiDbm: Int?,
        val atMs: Long,
        val isMine: Boolean,
    ) : ReceivedChat

    /** Phone [byId] relayed our own packet `(type, seq)`, so it received it. */
    data class Relayed(
        val type: PacketType,
        val seq: Long,
        val byId: Int,
        val atMs: Long,
    ) : ReceivedChat
}
