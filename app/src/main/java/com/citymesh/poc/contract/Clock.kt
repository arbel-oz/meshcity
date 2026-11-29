package com.citymesh.poc.contract

/** Source of wall-clock time. Logic never calls the system clock directly (CONVENTIONS §2.3). */
fun interface Clock {
    /** Local wall-clock time in milliseconds since the epoch. */
    fun nowMs(): Long

    companion object {
        /** The real system clock. */
        val SYSTEM: Clock = Clock { System.currentTimeMillis() }
    }
}
