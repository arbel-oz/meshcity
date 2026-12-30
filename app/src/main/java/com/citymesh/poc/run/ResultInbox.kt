package com.citymesh.poc.run

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.OriginResult
import com.citymesh.poc.contract.RunResult

/** RESULT pages the coordinator has received for run [runId] from [phoneIds] (SPEC §7.5). */
class ResultInbox(
    val runId: Int,
    private val phoneIds: List<Int>,
    private val pages: Int,
) {
    private val received = phoneIds.associateWith { mutableMapOf<Int, RunResult>() }

    /** True if every page of every phone arrived. */
    val isComplete: Boolean get() = received.values.all { it.size == pages }

    /** Stores one page; phones and pages that were not asked for are ignored. */
    fun add(
        originId: Int,
        message: ControlMessage.Result,
    ) {
        if (message.page < pages) received[originId]?.put(message.page, message.result)
    }

    /** Phones whose [page] is missing, bit `(id − 1)`. */
    fun missingMask(page: Int): Int {
        if (page >= pages) return 0
        return phoneIds.filter { page !in received.getValue(it) }.fold(0) { mask, id -> mask or (1 shl (id - 1)) }
    }

    /** Whole results, by originId, of the phones whose pages all arrived. */
    fun complete(): Map<Int, RunResult> =
        received.filterValues { it.size == pages }.mapValues { (_, byPage) ->
            val first = byPage.getValue(0)
            val origins = (0 until pages).flatMap { byPage.getValue(it).origins }
            first.copy(origins = origins + List(maxOf(0, Constants.MAX_ORIGIN_ID - origins.size)) { OriginResult() })
        }
}
