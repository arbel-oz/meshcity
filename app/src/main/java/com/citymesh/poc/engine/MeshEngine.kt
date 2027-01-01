package com.citymesh.poc.engine

import com.citymesh.poc.contract.BurstParams
import com.citymesh.poc.contract.BurstTag
import com.citymesh.poc.contract.ChatContent
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.HelloInfo
import com.citymesh.poc.contract.HelloStatus
import com.citymesh.poc.contract.MeshEngineApi
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketKey
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.Radio
import com.citymesh.poc.contract.ReceivedChat
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.packet.ChatPayload
import com.citymesh.poc.packet.ControlDecodeResult
import com.citymesh.poc.packet.ControlPayload
import com.citymesh.poc.packet.DecodeResult
import com.citymesh.poc.packet.HelloPayload
import com.citymesh.poc.packet.PacketCodec
import com.citymesh.poc.packet.PayloadPattern
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The mesh engine: receive pipeline, relay rule and packet building (SPEC §5). Everything runs
 * in one coroutine reading [events]; public calls and radio callbacks only post to it, so no
 * state is shared between threads (CONVENTIONS §2.3).
 *
 * @param myId this phone's originId, read on every use (it can be set in Setup after start-up).
 */
class MeshEngine(
    private val radio: Radio,
    private val clock: Clock,
    private val random: Random,
    private val eventSink: EventSink,
    private val myId: () -> Int,
    private val appVersionCode: Int,
    private val scope: CoroutineScope,
) : MeshEngineApi {
    private sealed interface Event {
        class Received(
            val bytes: ByteArray,
            val rssiDbm: Int,
            val atMs: Long,
        ) : Event

        class RelayDue(
            val key: PacketKey,
            val myIdAtSchedule: Int,
        ) : Event

        class CancelAnswer(
            val key: PacketKey,
            val relay: QueuedRelay,
            val removed: Boolean,
        ) : Event

        class BeginRun(
            val runId: Int,
            val config: RunConfig,
        ) : Event

        data object EndRun : Event

        class SendData(
            val runId: Int,
            val seq: Long,
        ) : Event

        class SendHello(
            val runId: Int,
            val status: HelloStatus,
        ) : Event

        class SendControl(
            val runId: Int,
            val message: ControlMessage,
        ) : Event

        class SendChat(
            val content: ChatContent,
        ) : Event

        class BurstStarted(
            val tag: BurstTag,
            val atMs: Long,
        ) : Event

        class ResendDue(
            val wait: ResendWait,
        ) : Event

        data object StatsTick : Event
    }

    private val events = Channel<Event>(Channel.UNLIMITED)
    private val dedup = DedupGate()
    private val controlDedup = DedupGate()
    private val relays = RelayScheduler(random)
    private val resends = ResendScheduler()
    private var config: RunConfig = RunConfig.DEFAULT
    private var runId: Int? = null
    private val nextControlSeq = mutableMapOf<PacketType, Long>()

    @Volatile
    private var controlListener: (ReceivedControl) -> Unit = {}

    @Volatile
    private var chatListener: (ReceivedChat) -> Unit = {}

    /** Starts the event loop, the STATS ticker and the radio. Call once. */
    fun start() {
        scope.launch { for (event in events) handle(event) }
        scope.launch {
            while (isActive) {
                delay(Constants.STATS_INTERVAL_MS)
                events.send(Event.StatsTick)
            }
        }
        radio.start(
            listener = { bytes, rssiDbm, atMs -> events.trySend(Event.Received(bytes, rssiDbm, atMs)) },
            onBurstStarted = { tag -> events.trySend(Event.BurstStarted(tag, clock.nowMs())) },
        )
    }

    /** Stops the radio. The loop ends when [scope] is cancelled. */
    fun stop() {
        radio.stop()
    }

    override fun beginRun(
        runId: Int,
        config: RunConfig,
    ) {
        events.trySend(Event.BeginRun(runId, config))
    }

    override fun endRun() {
        events.trySend(Event.EndRun)
    }

    override fun sendData(
        runId: Int,
        seq: Long,
    ) {
        events.trySend(Event.SendData(runId, seq))
    }

    override fun sendHello(
        runId: Int,
        status: HelloStatus,
    ) {
        events.trySend(Event.SendHello(runId, status))
    }

    override fun sendControl(
        runId: Int,
        message: ControlMessage,
    ) {
        events.trySend(Event.SendControl(runId, message))
    }

    override fun sendChat(content: ChatContent) {
        events.trySend(Event.SendChat(content))
    }

    /** [listener] runs on the engine's loop and must not block. */
    override fun setChatListener(listener: (ReceivedChat) -> Unit) {
        chatListener = listener
    }

    /** [listener] runs on the engine's loop and must only post its own work (must not block). */
    override fun setControlListener(listener: (ReceivedControl) -> Unit) {
        controlListener = listener
    }

    private fun handle(event: Event) {
        when (event) {
            is Event.Received -> onReceived(event.bytes, event.rssiDbm, event.atMs)
            is Event.RelayDue -> onRelayDue(event.key, event.myIdAtSchedule)
            is Event.CancelAnswer -> onCancelAnswer(event.key, event.relay, event.removed)
            is Event.BeginRun -> {
                runId = event.runId
                config = event.config
                dedup.clear()
                relays.clearData()
                resends.begin(config)
                radio.resetForRun()
            }
            Event.EndRun -> {
                runId = null
                config = RunConfig.DEFAULT
                relays.clearData()
                resends.begin(config)
                radio.clearData()
            }
            is Event.SendData -> onSendData(event.runId, event.seq)
            is Event.SendHello -> onSendHello(event.runId, event.status)
            is Event.SendControl -> onSendControl(event.runId, event.message)
            is Event.SendChat -> onSendChat(event.content)
            is Event.BurstStarted -> onBurstStarted(event.tag, event.atMs)
            is Event.ResendDue -> onResendDue(event.wait)
            Event.StatsTick ->
                log(
                    EventType.STATS,
                    queueDepth = radio.queueDepth,
                    detail = "active=${radio.activeBursts};maxSets=${radio.maxSets}",
                )
        }
    }

    private fun onReceived(
        bytes: ByteArray,
        rssiDbm: Int,
        atMs: Long,
    ) {
        val packet =
            when (val result = PacketCodec.decode(bytes, config.packetSize)) {
                is DecodeResult.Error ->
                    return log(EventType.CORRUPT, atMs = atMs, rssi = rssiDbm, detail = result.reason)
                is DecodeResult.Ok -> result.packet
            }
        val me = myId()
        if (packet.originId == me) {
            // Not relayed or logged; the run controller finds a second phone with our number in it.
            if (packet.type == PacketType.HELLO) deliverControl(packet, atMs)
            if (packet.lastHopId != me && packet.type != PacketType.DATA) {
                chatListener(ReceivedChat.Relayed(packet.type, packet.seq, packet.lastHopId, atMs))
            }
            if (packet.type == PacketType.DATA) onOwnData(packet, atMs, rssiDbm)
            return
        }
        val isData = packet.type == PacketType.DATA
        if (isData && !RssiGate.passes(rssiDbm, config.minRssi)) {
            return logPacket(EventType.DROPPED_RSSI, packet, atMs, rssiDbm)
        }
        if (isData && packet.runId != runId) {
            return logPacket(EventType.DROPPED_RUN, packet, atMs, rssiDbm)
        }
        val gate = if (isData) dedup else controlDedup
        if (gate.checkAndRemember(packet.key)) {
            logPacket(EventType.DUPLICATE, packet, atMs, rssiDbm)
            if (packet.lastHopId == me) return
            val toCancel = relays.heard(packet.key, packet.lastHopId) ?: return
            requestCancel(packet.key, toCancel)
            return
        }
        logPacket(EventType.RECEIVED, packet, atMs, rssiDbm)
        if (packet.type ==
            PacketType.CHAT
        ) {
            deliverChat(packet, atMs, rssiDbm)
        } else if (!isData) {
            deliverControl(packet, atMs)
        }
        if (!TtlGate.canRelay(packet.ttl)) return logPacket(EventType.DROPPED_TTL, packet, atMs, rssiDbm)
        val params = RelayParams.of(if (isData) config else RunConfig.DEFAULT)
        val delayMs = relays.schedule(packet, rssiDbm, params)
        val key = packet.key
        scope.launch {
            delay(delayMs)
            events.send(Event.RelayDue(key, me))
        }
    }

    /** SPEC §5.6: another phone repeated our message, so it needs no resend. */
    private fun onOwnData(
        packet: Packet,
        atMs: Long,
        rssiDbm: Int,
    ) {
        if (packet.lastHopId == packet.originId || packet.runId != runId) return
        if (!RssiGate.passes(rssiDbm, config.minRssi)) return
        val delayMs = resends.repeatHeard(packet.seq, atMs) ?: return
        logPacket(EventType.REPEAT_HEARD, packet, atMs, rssiDbm, detail = "delayMs=$delayMs")
    }

    private fun onBurstStarted(
        tag: BurstTag,
        atMs: Long,
    ) {
        if (tag.type != PacketType.DATA || tag.originId != myId()) return
        resends.burstStarted(tag.seq, atMs)?.let(::startWait)
    }

    private fun startWait(wait: ResendWait) {
        scope.launch {
            delay(wait.waitMs)
            events.send(Event.ResendDue(wait))
        }
    }

    private fun onResendDue(wait: ResendWait) {
        val queueDepth = radio.queueDepth
        when (val decision = resends.due(wait, queueDepth) ?: return) {
            is ResendDecision.Resend -> {
                enqueue(decision.packet)
                logPacket(
                    EventType.RESENT,
                    decision.packet,
                    queueDepth = radio.queueDepth,
                    detail = "attempt=${decision.attempt};waitMs=${wait.waitMs}",
                )
            }
            is ResendDecision.Skip -> {
                logPacket(EventType.RESEND_SKIPPED, decision.packet, detail = "queue=$queueDepth")
                decision.nextWait?.let(::startWait)
            }
        }
    }

    private fun onRelayDue(
        key: PacketKey,
        me: Int,
    ) {
        when (val decision = relays.due(key, me) ?: return) {
            is RelayDecision.Suppress ->
                logPacket(EventType.SUPPRESSED, decision.packet, detail = "heard=${decision.heard}")
            is RelayDecision.Relay -> {
                enqueue(decision.copy)
                logPacket(EventType.RELAYED, decision.copy, queueDepth = radio.queueDepth)
            }
        }
    }

    /** SPEC §5.4: a queued relay heard k other phones; ask the radio to drop it if still waiting. */
    private fun requestCancel(
        key: PacketKey,
        relay: QueuedRelay,
    ) {
        val copy = relay.copy
        radio.cancel(BurstTag(copy.type, copy.originId, copy.seq)) { removed ->
            events.trySend(Event.CancelAnswer(key, relay, removed))
        }
    }

    private fun onCancelAnswer(
        key: PacketKey,
        relay: QueuedRelay,
        removed: Boolean,
    ) {
        val wasTracked = relays.forgetQueued(key)
        if (removed && wasTracked) {
            logPacket(
                EventType.RELAY_CANCELLED,
                relay.copy,
                queueDepth = radio.queueDepth,
                detail = "heard=${relay.heard}",
            )
        }
    }

    private fun deliverControl(
        packet: Packet,
        atMs: Long,
    ) {
        val received =
            when (packet.type) {
                PacketType.HELLO ->
                    HelloPayload.decode(packet.payload)?.let {
                        ReceivedControl.Hello(packet.runId, packet.originId, it)
                    }
                PacketType.CONTROL ->
                    (ControlPayload.decode(packet.payload) as? ControlDecodeResult.Ok)?.let {
                        ReceivedControl.Control(packet.runId, packet.originId, it.message, packet.sentAt, atMs)
                    }
                PacketType.DATA, PacketType.CHAT -> null
            }
        if (received != null) controlListener(received)
    }

    private fun deliverChat(
        packet: Packet,
        atMs: Long,
        rssiDbm: Int?,
    ) {
        val content = ChatPayload.decode(packet.payload) ?: return
        val isMine = packet.originId == myId()
        chatListener(
            ReceivedChat.Message(packet.originId, packet.seq, content, packet.hops, rssiDbm, atMs, isMine),
        )
    }

    private fun onSendChat(content: ChatContent) {
        val payload = ChatPayload.encode(content)
        if (ChatPayload.decode(payload) == null) return // blank after cleaning; receivers would reject it
        val packet = sendOwnControl(PacketType.CHAT, runId = 0, payload)
        deliverChat(packet, packet.sentAt, rssiDbm = null)
    }

    private fun onSendData(
        runId: Int,
        seq: Long,
    ) {
        val me = myId()
        val payload = PayloadPattern.fill(me, seq, config.packetSize - Constants.HEADER_SIZE)
        val packet = Packet(PacketType.DATA, runId, me, seq, me, config.ttl, 0, clock.nowMs(), payload)
        if (runId == this.runId) resends.sent(packet)
        enqueue(packet)
        logPacket(EventType.SENT, packet, queueDepth = radio.queueDepth)
    }

    private fun onSendHello(
        runId: Int,
        status: HelloStatus,
    ) {
        val info = HelloInfo(radio.capabilities, radio.maxSets, appVersionCode, status)
        sendOwnControl(PacketType.HELLO, runId, HelloPayload.encode(info))
    }

    private fun onSendControl(
        runId: Int,
        message: ControlMessage,
    ) {
        sendOwnControl(PacketType.CONTROL, runId, ControlPayload.encode(message))
    }

    private fun sendOwnControl(
        type: PacketType,
        runId: Int,
        payload: ByteArray,
    ): Packet {
        // Starts at the Unix time, so packets sent after an app restart are not taken for old ones.
        val seq = nextControlSeq[type] ?: (clock.nowMs() / 1_000)
        nextControlSeq[type] = seq + 1
        val me = myId()
        val packet = Packet(type, runId, me, seq, me, Constants.CONTROL_TTL, 0, clock.nowMs(), payload)
        enqueue(packet)
        return packet
    }

    private fun enqueue(packet: Packet) {
        val source = if (packet.type == PacketType.DATA) config else RunConfig.DEFAULT
        val params = BurstParams(source.burstMs, source.secondaryPhy, source.txPower)
        radio.enqueue(PacketCodec.encode(packet), params, BurstTag(packet.type, packet.originId, packet.seq))
    }

    private fun logPacket(
        event: EventType,
        packet: Packet,
        atMs: Long = clock.nowMs(),
        rssi: Int? = null,
        queueDepth: Int? = null,
        detail: String? = null,
    ) {
        eventSink.log(
            MeshEvent(
                localTsMs = atMs,
                event = event,
                type = packet.type,
                originId = packet.originId,
                seq = packet.seq,
                lastHopId = packet.lastHopId,
                ttl = packet.ttl,
                hops = packet.hops,
                rssi = rssi,
                sentAt = packet.sentAt,
                queueDepth = queueDepth,
                detail = detail,
            ),
        )
    }

    private fun log(
        event: EventType,
        atMs: Long = clock.nowMs(),
        rssi: Int? = null,
        queueDepth: Int? = null,
        detail: String? = null,
    ) {
        eventSink.log(
            MeshEvent(localTsMs = atMs, event = event, rssi = rssi, queueDepth = queueDepth, detail = detail),
        )
    }
}
