package com.citymesh.poc.run

import com.citymesh.poc.contract.Constants

/** Participants of a run, collected from HELLOs by the coordinator (SPEC §7.1). */
class Roster(
    selfId: Int,
) {
    private val ids = sortedSetOf(selfId)

    /** Adds [originId] if it is a valid id. */
    fun add(originId: Int) {
        if (originId in 1..Constants.MAX_ORIGIN_ID) ids += originId
    }

    /** Removes [originId]. */
    fun remove(originId: Int) {
        ids -= originId
    }

    /** True if [originId] is in the roster. */
    operator fun contains(originId: Int): Boolean = originId in ids

    /** Ids in the roster, ascending. */
    val members: List<Int> get() = ids.toList()

    /** `rosterMask`: bit `(id − 1)` set for every member (SPEC §4.3). */
    val mask: Int get() = ids.fold(0) { mask, id -> mask or (1 shl (id - 1)) }
}
