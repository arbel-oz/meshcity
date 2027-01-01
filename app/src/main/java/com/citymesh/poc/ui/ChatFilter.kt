package com.citymesh.poc.ui

import com.citymesh.poc.chat.ChatKind
import com.citymesh.poc.chat.ChatLine

/** Which lines the chat room shows. */
enum class ChatFilter {
    ALL,
    PEOPLE,
    TESTS,
    ;

    /** The part of [lines] this filter shows. */
    fun apply(lines: List<ChatLine>): List<ChatLine> =
        when (this) {
            ALL -> lines
            PEOPLE -> lines.filter { it.kind == ChatKind.PERSON }
            TESTS -> lines.filter { it.kind != ChatKind.PERSON }
        }
}
