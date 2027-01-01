package com.citymesh.poc.metrics

import com.citymesh.poc.contract.GeoPosition
import com.citymesh.poc.contract.RunSummary
import java.util.Locale

/** The coordinator's result file (SPEC §8.4): `# key=value` lines, then one row per phone pair. */
object ResultFormat {
    private const val COLUMNS = "originId,receiverId,sent,received,p50LatencyMs,p95LatencyMs,distanceM"

    /** `run_<runId 4 digits>.csv`. */
    fun fileName(runId: Int): String = "run_%04d.csv".format(Locale.ROOT, runId)

    /** The whole file as text. */
    fun text(summary: RunSummary): String {
        val phones =
            summary.phoneResults.toSortedMap().map { (id, r) ->
                "phone.$id" to
                    "sent=${r.sent};relayed=${r.relayed};suppressed=${r.suppressed};maxQueue=${r.maxQueueDepth};" +
                    "advErrors=${r.advErrors};scanErrors=${r.scanErrors};corrupt=${r.corrupt};" +
                    "resent=${r.resent};${position(r.position)}"
            }
        val header = (values(summary).toList() + phones).map { (key, value) -> "# $key=$value" }
        val rows =
            summary.pairs.map {
                listOf(
                    it.originId,
                    it.receiverId,
                    it.sent,
                    it.received,
                    it.p50LatencyMs,
                    it.p95LatencyMs,
                    it.distanceM,
                ).joinToString(",") { cell -> cell?.toString().orEmpty() }
            }
        return (header + COLUMNS + rows).joinToString("\n", postfix = "\n")
    }

    private fun values(summary: RunSummary): Map<String, Any> {
        val c = summary.config
        val results = summary.phoneResults.values
        return linkedMapOf(
            "runId" to summary.runId,
            "devices" to summary.rosterIds.size,
            "missingResults" to summary.missingResultIds.joinToString(" "),
            "deliveryPct" to decimal(summary.deliveryPct),
            "worstP95Ms" to (summary.worstP95Ms ?: ""),
            "txPerMessage" to decimal(summary.txPerMessage),
            "maxQueueDepth" to (results.maxOfOrNull { it.maxQueueDepth } ?: ""),
            "advErrors" to results.sumOf { it.advErrors },
            "scanErrors" to results.sumOf { it.scanErrors },
            "corrupt" to results.sumOf { it.corrupt },
            "resent" to results.sumOf { it.resent },
            "burstMs" to c.burstMs,
            "secondaryPhy" to c.secondaryPhy.label,
            "txPower" to c.txPower.name,
            "ttl" to c.ttl,
            "k" to c.k,
            "backoffMinMs" to c.backoffMinMs,
            "backoffMaxMs" to c.backoffMaxMs,
            "jitterMaxMs" to c.jitterMaxMs,
            "minRssi" to c.minRssi,
            "rateMilliPerSec" to c.rateMilliPerSec,
            "rateJitterPct" to c.rateJitterPct,
            "messageCount" to c.messageCount,
            "graceSec" to c.graceSec,
            "packetSize" to c.packetSize,
            "resendMax" to c.resendMax,
            "gpsLog" to c.gpsLog,
        )
    }

    private fun position(position: GeoPosition?): String = position?.describe() ?: "lat=;lon=;accM="

    private fun decimal(value: Double?): String = value?.let { "%.2f".format(Locale.ROOT, it) }.orEmpty()
}
