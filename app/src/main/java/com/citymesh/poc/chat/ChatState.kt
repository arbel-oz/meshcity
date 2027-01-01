package com.citymesh.poc.chat

import com.citymesh.poc.contract.Constants

/** Everything the chat screen shows: [lines] oldest first, and the other [phones] by originId. */
data class ChatState(
    val lines: List<ChatLine> = emptyList(),
    val phones: Map<Int, ChatPhone> = emptyMap(),
    val nextLineId: Long = 1,
    val isRunActive: Boolean = false,
    val tally: RunTally = RunTally(),
) {
    /** Phones heard within [Constants.PHONE_MISSING_SEC], ascending by originId. */
    fun phonesNearby(nowMs: Long): List<ChatPhone> =
        phones.values
            .filter { nowMs - it.lastHeardMs <= Constants.PHONE_MISSING_SEC * 1_000L }
            .sortedBy { it.originId }

    /** Messages from other people that came after line [lastSeenId]. */
    fun unreadAfter(lastSeenId: Long): Int =
        lines.count { it.id > lastSeenId && it.kind == ChatKind.PERSON && !it.isMine }
}
