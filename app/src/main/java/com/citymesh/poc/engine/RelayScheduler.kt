package com.citymesh.poc.engine

import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketKey
import com.citymesh.poc.contract.PacketType
import kotlin.random.Random

/**
 * Pending and queued relays and the RSSI backoff (SPEC §5.2–§5.4). Pure logic; the engine owns
 * the timers and the radio calls. Idea from Meshtastic's managed flooding (weak signal relays
 * first); no code was copied.
 */
class RelayScheduler(
    private val random: Random,
) {
    private class Pending(
        val packet: Packet,
        val k: Int,
        val heardFrom: MutableSet<Int>,
    )

    private class Queued(
        val copy: Packet,
        val k: Int,
        val heardFrom: MutableSet<Int>,
        var isCancelRequested: Boolean = false,
    )

    private val pending = mutableMapOf<PacketKey, Pending>()
    private val queued = mutableMapOf<PacketKey, Queued>()

    /** Number of relays waiting for their timer. */
    val size: Int get() = pending.size

    /** Number of relays handed to the radio that may still be waiting in its queue. */
    val queuedSize: Int get() = queued.size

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

    /**
     * Records that [hopId] relayed [key] while its relay is pending or queued. Returns the relay
     * to remove from the radio queue when a queued relay has now heard `k` other phones, once per
     * relay; otherwise null. See SPEC §5.4.
     */
    fun heard(
        key: PacketKey,
        hopId: Int,
    ): QueuedRelay? {
        pending[key]?.let {
            it.heardFrom.add(hopId)
            return null
        }
        val entry = queued[key] ?: return null
        entry.heardFrom.add(hopId)
        if (entry.isCancelRequested || entry.heardFrom.size - 1 < entry.k) return null
        entry.isCancelRequested = true
        return QueuedRelay(entry.copy, entry.heardFrom.size)
    }

    /**
     * Stops tracking the queued relay of [key] (the radio answered the removal request). Returns
     * false if it was no longer tracked, e.g. a run began meanwhile. See SPEC §5.4.
     */
    fun forgetQueued(key: PacketKey): Boolean = queued.remove(key) != null

    /** Drops all pending and queued DATA relays; called when a run begins or ends. See SPEC §5.4. */
    fun clearData() {
        pending.keys.removeAll { it.type == PacketType.DATA }
        queued.keys.removeAll { it.type == PacketType.DATA }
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
        val copy = p.copy(ttl = p.ttl - 1, hops = p.hops + 1, lastHopId = myId)
        queued[key] = Queued(copy, entry.k, entry.heardFrom)
        // HELLO and CONTROL relays are tracked across runs; forget the oldest so memory stays bounded.
        if (queued.size > MAX_QUEUED) queued.remove(queued.keys.first())
        return RelayDecision.Relay(copy)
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

    private companion object {
        const val MAX_QUEUED = 1_024
    }
}
