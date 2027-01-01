package com.citymesh.poc.contract

/** Content of a CHAT payload: the sender's [name] and the [text] typed. See SPEC §4.5. */
data class ChatContent(
    val name: String,
    val text: String,
)
