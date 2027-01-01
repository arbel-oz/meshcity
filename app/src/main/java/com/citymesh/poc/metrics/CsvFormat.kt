package com.citymesh.poc.metrics

import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.RunHeader

/** The CSV log format of SPEC §8: file name, header lines and rows. Pure logic. */
object CsvFormat {
    /** Value of `meta.formatVersion`. */
    const val FORMAT_VERSION: Int = 1

    /** The column line of SPEC §8.2. */
    const val COLUMNS: String =
        "localTsMs,event,type,originId,seq,lastHopId,ttl,hops,rssi,sentAt,queueDepth,detail"

    /** `run_<runId 4 digits>_phone_<originId 2 digits>.csv`, e.g. `run_0007_phone_03.csv`. */
    fun fileName(
        runId: Int,
        originId: Int,
    ): String = "run_%04d_phone_%02d.csv".format(runId, originId)

    /** The `# key=value` lines of SPEC §8.1 in their exact order, then the column line. */
    fun headerLines(header: RunHeader): List<String> {
        val c = header.config
        val caps = header.capabilities
        val pairs =
            listOf(
                "meta.formatVersion" to header.formatVersion,
                "meta.appVersionCode" to header.appVersionCode,
                "meta.runId" to header.runId,
                "meta.originId" to header.originId,
                "meta.coordinator" to header.isCoordinator,
                "meta.model" to header.model,
                "meta.androidSdk" to header.androidSdk,
                "meta.clockOffsetMs" to (header.clockOffsetMs ?: "null"),
                "meta.caps.extAdv" to caps.hasExtendedAdvertising,
                "meta.caps.phy2m" to caps.has2mPhy,
                "meta.caps.phyCoded" to caps.hasCodedPhy,
                "meta.caps.maxAdvDataLength" to caps.maxAdvertisingDataLength,
                "config.startAtMs" to header.startAtMs,
                "config.burstMs" to c.burstMs,
                "config.secondaryPhy" to c.secondaryPhy.label,
                "config.txPower" to c.txPower.name,
                "config.ttl" to c.ttl,
                "config.k" to c.k,
                "config.backoffMinMs" to c.backoffMinMs,
                "config.backoffMaxMs" to c.backoffMaxMs,
                "config.jitterMaxMs" to c.jitterMaxMs,
                "config.minRssi" to c.minRssi,
                "config.rateMilliPerSec" to c.rateMilliPerSec,
                "config.rateJitterPct" to c.rateJitterPct,
                "config.messageCount" to c.messageCount,
                "config.graceSec" to c.graceSec,
                "config.packetSize" to c.packetSize,
                "config.resendMax" to c.resendMax,
                "config.gpsLog" to c.gpsLog,
                "roster" to header.rosterIds.sorted().joinToString(","),
            )
        return pairs.map { (key, value) -> "# $key=${oneLine(value.toString())}" } + COLUMNS
    }

    /** One CSV row; null fields are empty cells (SPEC §8.2). */
    fun row(event: MeshEvent): String =
        listOf(
            event.localTsMs,
            event.event.name,
            event.type?.name,
            event.originId,
            event.seq,
            event.lastHopId,
            event.ttl,
            event.hops,
            event.rssi,
            event.sentAt,
            event.queueDepth,
            event.detail?.let(::clean),
        ).joinToString(",") { it?.toString() ?: "" }

    // Commas and line breaks would break a CSV cell (SPEC §8.2: detail has no commas).
    private fun clean(value: String): String = oneLine(value).replace(',', ';')

    // Header values may contain commas (roster) but never line breaks.
    private fun oneLine(value: String): String = value.replace('\n', ' ').replace('\r', ' ')
}
