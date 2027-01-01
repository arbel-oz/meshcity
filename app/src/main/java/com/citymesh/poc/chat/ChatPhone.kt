package com.citymesh.poc.chat

/** Another phone heard on the mesh; [name] is null until it says it. */
data class ChatPhone(
    val originId: Int,
    val name: String?,
    val lastHeardMs: Long,
)
