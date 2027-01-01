package com.citymesh.poc.chat

/**
 * Another phone heard on the mesh.
 *
 * @property name null until the phone says it.
 * @property rssiDbm signal of the newest packet heard straight from it; null if only relays were heard.
 */
data class ChatPhone(
    val originId: Int,
    val name: String?,
    val lastHeardMs: Long,
    val rssiDbm: Int? = null,
)
