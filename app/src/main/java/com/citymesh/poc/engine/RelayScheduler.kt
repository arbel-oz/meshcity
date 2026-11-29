package com.citymesh.poc.engine

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketKey
import kotlin.random.Random

/**
 * Pending relays and the RSSI backoff (SPEC §5.2–§5.3). Pure logic; the engine owns the timers.
 * Idea from Meshtastic's managed flooding (weak signal relays first); no code was copied.
 */
class RelayScheduler(
    private val random: Random,
) {
    private class Pending(
        val packet: Packet,
        val k: Int,
        val heardFrom: MutableSet<Int>,
    )

    private val pending = mutableMapOf<PacketKey, Pending>()

    /** Number of relays waiting for their timer. */
    val size: Int get() = pending.size

    /**
     * Registers [packet] (first reception, heard from its `lastHopId`) and returns the delay in
     * ms before [due] must be called for its key.
     */
    fun schedule(
        packet: Packet,
        rssiDbm: Int,
        params: RelayParams,
    ): Long {
        pending[packet.key] = Pending(packet, params.k, mutableSetOf(packet.lastHopId))
        return delayMs(rssiDbm, params)
    }

    /** Records that [hopId] relayed [key] while it is pending. Ignored if nothing is pending. */
    fun heard(
        key: PacketKey,
        hopId: Int,
    ) {
        pending[key]?.heardFrom?.add(hopId)
    }

    /** Called when the timer of [key] fires; returns null if nothing is pending. */
    fun due(
        key: PacketKey,
        myId: Int,
    ): RelayDecision? {
        val entry = pending.remove(key) ?: return null
        val others = entry.heardFrom.size - 1
        if (others >= entry.k) return RelayDecision.Suppress(entry.packet, entry.heardFrom.size)
        val p = entry.packet
        return RelayDecision.Relay(p.copy(ttl = p.ttl - 1, hops = p.hops + 1, lastHopId = myId))
    }

    /** SPEC §5.2: weak signal → [RelayParams.backoffMinMs], strong → max, plus jitter. */
    fun delayMs(
        rssiDbm: Int,
        params: RelayParams,
    ): Long {
        val r = rssiDbm.coerceIn(Constants.RSSI_WEAK_DBM, Constants.RSSI_STRONG_DBM)
        val frac = (r - Constants.RSSI_WEAK_DBM).toDouble() / (Constants.RSSI_STRONG_DBM - Constants.RSSI_WEAK_DBM)
        val base = params.backoffMinMs + frac * (params.backoffMaxMs - params.backoffMinMs)
        val jitter = if (params.jitterMaxMs > 0) random.nextInt(params.jitterMaxMs + 1) else 0
        return base.toLong() + jitter
    }
}
