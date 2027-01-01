package com.citymesh.poc.contract

/**
 * Per-run parameters, sent in CONTROL START (SPEC §4.3). Defaults are the SPEC §1 values.
 * `startAtMs` and the roster travel next to it in [ControlMessage.Start].
 *
 * @property burstMs advertising time of one burst, 100–10000.
 * @property secondaryPhy PHY that carries the packet.
 * @property txPower advertising power.
 * @property ttl initial TTL of DATA, 0–255.
 * @property k suppression threshold, 1–4 (SPEC §5.3).
 * @property backoffMinMs relay delay at RSSI −100 dBm (SPEC §5.2).
 * @property backoffMaxMs relay delay at RSSI −40 dBm.
 * @property jitterMaxMs extra uniform relay delay, 0–255.
 * @property minRssi packets weaker than this are dropped; −127 = off. Signed.
 * @property rateMilliPerSec DATA send rate × 1000 (500 = 0.5 /s).
 * @property rateJitterPct ± jitter on each send interval, 0–100.
 * @property messageCount DATA packets each phone sends.
 * @property graceSec wait after the last send, 0–255.
 * @property packetSize total DATA packet size, 24–220.
 * @property resendMax resends of an own message that nobody repeated, 0–3; 0 = off (SPEC §5.6).
 * @property gpsLog 1 = log this phone's position during the run, 0 = off (SPEC §7.7).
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
    val resendMax: Int = 0,
    val gpsLog: Int = 0,
) {
    companion object {
        /** The SPEC §1 defaults; also used for HELLO/CONTROL relays outside a run. */
        val DEFAULT: RunConfig = RunConfig()
    }
}
