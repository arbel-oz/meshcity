package com.citymesh.poc.contract

/**
 * One phone's result of a run, sent to the coordinator in RESULT pages (SPEC §7.5).
 *
 * @property origins results by origin; index 0 is originId 1. In a RESULT page only its 8 origins.
 * @property resent own messages sent again (SPEC §5.6).
 * @property position most accurate fix of the run; null without one (SPEC §7.7).
 */
data class RunResult(
    val sent: Int,
    val relayed: Int,
    val suppressed: Int,
    val maxQueueDepth: Int,
    val advErrors: Int,
    val scanErrors: Int,
    val corrupt: Int,
    val origins: List<OriginResult>,
    val resent: Int = 0,
    val position: GeoPosition? = null,
) {
    /** The part of this result that RESULT page [page] carries, filled up to 8 origins. */
    fun page(page: Int): RunResult {
        val part = origins.drop(page * ORIGINS_PER_PAGE).take(ORIGINS_PER_PAGE)
        return copy(origins = part + List(ORIGINS_PER_PAGE - part.size) { OriginResult() })
    }

    companion object {
        /** Origins in one RESULT page. */
        const val ORIGINS_PER_PAGE: Int = 8
    }
}
