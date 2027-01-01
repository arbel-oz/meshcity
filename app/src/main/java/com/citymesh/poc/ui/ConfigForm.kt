package com.citymesh.poc.ui

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower

/**
 * Text values of the coordinator's parameter form (every `[P]` of SPEC §1) and their validation.
 * Pure logic; the Run screen only shows it.
 */
data class ConfigForm(
    val fields: Map<String, String> = fromConfig(RunConfig.DEFAULT),
    val secondaryPhy: SecondaryPhy = RunConfig.DEFAULT.secondaryPhy,
    val txPower: TxPower = RunConfig.DEFAULT.txPower,
) {
    /** Returns a copy with field [key] set to [value]. */
    fun with(
        key: String,
        value: String,
    ): ConfigForm = copy(fields = fields + (key to value))

    /** Field names that are not valid numbers in their SPEC range. */
    fun invalidFields(): List<String> =
        RANGES.filter { (key, range) -> fields[key]?.trim()?.toIntOrNull()?.let { it in range } != true }.keys.toList()

    /** The config, or null if any field is invalid. */
    fun toConfigOrNull(): RunConfig? {
        if (invalidFields().isNotEmpty()) return null

        fun v(key: String): Int = fields.getValue(key).trim().toInt()
        return RunConfig(
            burstMs = v(BURST_MS),
            secondaryPhy = secondaryPhy,
            txPower = txPower,
            ttl = v(TTL),
            k = v(K),
            backoffMinMs = v(BACKOFF_MIN_MS),
            backoffMaxMs = v(BACKOFF_MAX_MS),
            jitterMaxMs = v(JITTER_MAX_MS),
            minRssi = v(MIN_RSSI),
            rateMilliPerSec = v(RATE_MILLI_PER_SEC),
            rateJitterPct = v(RATE_JITTER_PCT),
            messageCount = v(MESSAGE_COUNT),
            graceSec = v(GRACE_SEC),
            packetSize = v(PACKET_SIZE),
            resendMax = v(RESEND_MAX),
            gpsLog = v(GPS_LOG),
        )
    }

    /** Field keys (the SPEC names) and ranges. */
    companion object {
        const val BURST_MS = "burstMs"
        const val TTL = "ttl"
        const val K = "k"
        const val BACKOFF_MIN_MS = "backoffMinMs"
        const val BACKOFF_MAX_MS = "backoffMaxMs"
        const val JITTER_MAX_MS = "jitterMaxMs"
        const val MIN_RSSI = "minRssi"
        const val RATE_MILLI_PER_SEC = "rateMilliPerSec"
        const val RATE_JITTER_PCT = "rateJitterPct"
        const val MESSAGE_COUNT = "messageCount"
        const val GRACE_SEC = "graceSec"
        const val PACKET_SIZE = "packetSize"
        const val RESEND_MAX = "resendMax"
        const val GPS_LOG = "gpsLog"

        /** Allowed range of each field (SPEC §1 and the START byte sizes of §4.3). */
        val RANGES: Map<String, IntRange> =
            linkedMapOf(
                BURST_MS to 100..10_000,
                TTL to 0..255,
                K to 1..4,
                BACKOFF_MIN_MS to 0..65_535,
                BACKOFF_MAX_MS to 0..65_535,
                JITTER_MAX_MS to 0..255,
                MIN_RSSI to -127..0,
                RATE_MILLI_PER_SEC to 1..65_535,
                RATE_JITTER_PCT to 0..100,
                MESSAGE_COUNT to 1..65_535,
                GRACE_SEC to 0..255,
                PACKET_SIZE to Constants.MIN_PACKET_SIZE..Constants.MAX_PACKET_SIZE,
                RESEND_MAX to 0..3,
                GPS_LOG to 0..1,
            )

        /** The form showing [config]. */
        fun of(config: RunConfig): ConfigForm = ConfigForm(fromConfig(config), config.secondaryPhy, config.txPower)

        /** Text values of [config]. */
        fun fromConfig(config: RunConfig): Map<String, String> =
            mapOf(
                BURST_MS to config.burstMs,
                TTL to config.ttl,
                K to config.k,
                BACKOFF_MIN_MS to config.backoffMinMs,
                BACKOFF_MAX_MS to config.backoffMaxMs,
                JITTER_MAX_MS to config.jitterMaxMs,
                MIN_RSSI to config.minRssi,
                RATE_MILLI_PER_SEC to config.rateMilliPerSec,
                RATE_JITTER_PCT to config.rateJitterPct,
                MESSAGE_COUNT to config.messageCount,
                GRACE_SEC to config.graceSec,
                PACKET_SIZE to config.packetSize,
                RESEND_MAX to config.resendMax,
                GPS_LOG to config.gpsLog,
            ).mapValues { it.value.toString() }
    }
}
