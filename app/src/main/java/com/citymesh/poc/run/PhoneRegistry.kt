package com.citymesh.poc.run

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.HelloInfo
import com.citymesh.poc.contract.PhoneStatus

/** The coordinator's list of phones, built from their HELLOs (SPEC §7.4). Pure logic. */
class PhoneRegistry(
    private val appVersionCode: Int,
) {
    private class Entry(
        val info: HelloInfo,
        val lastSeenMs: Long,
        val conflictUntilMs: Long,
        var isExpected: Boolean,
    )

    private val entries = sortedMapOf<Int, Entry>()

    /** Phones the coordinator waits for. */
    val expectedIds: Set<Int> get() = entries.filterValues { it.isExpected }.keys

    /** Highest run any phone knows; 0 if none. */
    val highestRunId: Int get() = entries.values.maxOfOrNull { it.info.status.lastRunId } ?: 0

    /** Records a HELLO. A new phone is expected until [setExpected] says otherwise. */
    fun onHello(
        originId: Int,
        info: HelloInfo,
        nowMs: Long,
    ) {
        val installId = info.status.installId
        // The same phone under a new number: forget the old number.
        entries.entries.removeAll { it.key != originId && it.value.info.status.installId == installId }
        val previous = entries[originId]
        val isOther = previous != null && previous.info.status.installId != installId
        val wasHeardLately = previous != null && nowMs - previous.lastSeenMs < MISSING_MS
        val conflictUntilMs = if (isOther && wasHeardLately) nowMs + MISSING_MS else previous?.conflictUntilMs ?: 0
        entries[originId] = Entry(info, nowMs, conflictUntilMs, previous?.isExpected ?: true)
    }

    /** Includes phone [originId] in the next runs or leaves it out. */
    fun setExpected(
        originId: Int,
        expected: Boolean,
    ) {
        entries[originId]?.isExpected = expected
    }

    /**
     * The list for the UI. Phones are silent during a run: those in [silentIds] are never missing,
     * and for the others silence counts from [idleSinceMs].
     */
    fun snapshot(
        nowMs: Long,
        idleSinceMs: Long,
        silentIds: Collection<Int>,
    ): List<PhoneStatus> =
        entries.map { (originId, entry) ->
            PhoneStatus(
                originId = originId,
                name = entry.info.status.name,
                batteryPct = entry.info.status.batteryPct,
                isExpected = entry.isExpected,
                isMissing = originId !in silentIds && nowMs - maxOf(entry.lastSeenMs, idleSinceMs) > MISSING_MS,
                hasNumberConflict = nowMs < entry.conflictUntilMs,
                hasOtherVersion = entry.info.appVersionCode != appVersionCode,
            )
        }

    private companion object {
        const val MISSING_MS = Constants.PHONE_MISSING_SEC * 1_000L
    }
}
