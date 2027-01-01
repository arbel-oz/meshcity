package com.citymesh.poc.chat

/** What a [ChatLine] is. */
enum class ChatKind {
    /** Typed by a person. */
    PERSON,

    /** A DATA packet of a test run. */
    TEST,

    /** A test run started. */
    RUN_STARTED,

    /** A test run ended. */
    RUN_ENDED,
}
