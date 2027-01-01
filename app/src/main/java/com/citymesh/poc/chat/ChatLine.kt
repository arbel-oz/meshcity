package com.citymesh.poc.chat

/**
 * One line of the chat room.
 *
 * @property id unique and ascending, in order of arrival.
 * @property name sender's name as sent with a chat message; null for the other kinds.
 * @property heardByIds our own chat message: phones heard relaying it, so they have it.
 */
data class ChatLine(
    val id: Long,
    val kind: ChatKind,
    val atMs: Long,
    val originId: Int = 0,
    val seq: Long = 0,
    val name: String? = null,
    val text: String = "",
    val isMine: Boolean = false,
    val hops: Int = 0,
    val rssiDbm: Int? = null,
    val heardByIds: Set<Int> = emptySet(),
)
