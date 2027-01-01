package com.citymesh.poc.engine

/** One wait for a repeat of message [seq]; [id] tells it from older waits for the same message. */
data class ResendWait(
    val id: Long,
    val seq: Long,
    val waitMs: Long,
)
