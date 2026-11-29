package com.citymesh.poc.contract

/**
 * Secondary PHY of a burst. [code] is the START byte value (SPEC §4.3); [label] is the CSV
 * value (SPEC §8.1).
 */
enum class SecondaryPhy(
    val code: Int,
    val label: String,
) {
    PHY_1M(1, "1M"),
    PHY_2M(2, "2M"),
    CODED(3, "CODED"),
    ;

    companion object {
        /** Returns the PHY for [code], or null if unknown. */
        fun fromCode(code: Int): SecondaryPhy? = entries.firstOrNull { it.code == code }
    }
}

/** Advertising TX power level. [code] is the START byte value. See SPEC §4.3. */
enum class TxPower(
    val code: Int,
) {
    ULTRA_LOW(0),
    LOW(1),
    MEDIUM(2),
    HIGH(3),
    ;

    companion object {
        /** Returns the level for [code], or null if unknown. */
        fun fromCode(code: Int): TxPower? = entries.firstOrNull { it.code == code }
    }
}

/**
 * Per-run parameters, sent in CONTROL START. Defaults are the SPEC §1 values.
 * `startAtMs` and the roster travel next to it in [ControlMessage.Start].
 */
data class RunConfig(
    val burstMs: Int = 2_000,
    val secondaryPhy: SecondaryPhy = SecondaryPhy.PHY_2M,
    val txPower: TxPower = TxPower.HIGH,
    val ttl: Int = 7,
    val k: Int = 2,
    val backoffMinMs: Int = 20,
    val backoffMaxMs: Int = 300,
    val jitterMaxMs: Int = 50,
    val minRssi: Int = Constants.MIN_RSSI_OFF_DBM,
    val rateMilliPerSec: Int = 500,
    val rateJitterPct: Int = 20,
    val messageCount: Int = 100,
    val graceSec: Int = 30,
    val packetSize: Int = Constants.MAX_PACKET_SIZE,
) {
    companion object {
        /** The SPEC §1 defaults; also used for HELLO/CONTROL relays outside a run. */
        val DEFAULT: RunConfig = RunConfig()
    }
}
