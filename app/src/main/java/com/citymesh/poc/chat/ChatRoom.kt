package com.citymesh.poc.chat

import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.ReceivedChat
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The chat room: chat messages, and the DATA packets of test runs as they happen. It only
 * listens, so it cannot change a measurement. Kept in memory only. Safe to call from any thread
 * (atomic [MutableStateFlow.update]).
 *
 * @param myId this phone's originId; it is never listed among the phones heard.
 */
class ChatRoom(
    private val myId: () -> Int?,
) : EventSink {
    private val mutableState = MutableStateFlow(ChatState())

    /** Current content, for the UI. */
    val state: StateFlow<ChatState> = mutableState.asStateFlow()

    override fun log(event: MeshEvent) {
        when (event.event) {
            EventType.SENT, EventType.RECEIVED -> onPacket(event)
            EventType.PHASE -> onPhase(event)
            else -> Unit
        }
    }

    /** Called by the engine for chat messages and for relays of our own packets. */
    fun onChat(received: ReceivedChat) {
        when (received) {
            is ReceivedChat.Message -> onMessage(received)
            is ReceivedChat.Relayed -> onRelayed(received)
        }
    }

    /** Learns names from HELLOs. */
    fun onControl(
        received: ReceivedControl,
        atMs: Long,
    ) {
        if (received !is ReceivedControl.Hello) return
        mutableState.update { it.heard(received.originId, atMs, received.info.status.name) }
    }

    private fun onMessage(message: ReceivedChat.Message) {
        val line =
            ChatLine(
                id = 0,
                kind = ChatKind.PERSON,
                atMs = message.atMs,
                originId = message.originId,
                seq = message.seq,
                name = message.content.name,
                text = message.content.text,
                isMine = message.isMine,
                hops = message.hops,
                rssiDbm = message.rssiDbm,
            )
        mutableState.update {
            val heard = if (message.isMine) it else it.heard(message.originId, message.atMs, message.content.name)
            heard.add(line)
        }
    }

    private fun onRelayed(relayed: ReceivedChat.Relayed) {
        mutableState.update { state ->
            val heard = state.heard(relayed.byId, relayed.atMs)
            if (relayed.type != PacketType.CHAT) return@update heard
            val index =
                heard.lines.indexOfLast { it.kind == ChatKind.PERSON && it.isMine && it.seq == relayed.seq }
            val line = heard.lines.getOrNull(index)
            if (line == null || relayed.byId in line.heardByIds) return@update heard
            val lines = heard.lines.toMutableList()
            lines[index] = line.copy(heardByIds = line.heardByIds + relayed.byId)
            heard.copy(lines = lines)
        }
    }

    private fun onPacket(event: MeshEvent) {
        val originId = event.originId ?: return
        val isMine = event.event == EventType.SENT
        mutableState.update { state ->
            var next = state
            if (!isMine) {
                next = next.heard(originId, event.localTsMs)
                event.lastHopId?.let { next = next.heard(it, event.localTsMs, rssiDbm = event.rssi) }
            }
            if (event.type != PacketType.DATA) return@update next
            next.copy(tally = next.tally.plus(isMine, event.hops ?: 0)).add(
                ChatLine(
                    id = 0,
                    kind = ChatKind.TEST,
                    atMs = event.localTsMs,
                    originId = originId,
                    seq = event.seq ?: 0,
                    isMine = isMine,
                    hops = event.hops ?: 0,
                    rssiDbm = event.rssi,
                ),
            )
        }
    }

    private fun onPhase(event: MeshEvent) {
        // The detail of a late start is "RUNNING late=<ms>".
        val phase = event.detail?.substringBefore(' ')
        val isStart = phase == RunPhase.RUNNING.name
        val isEnd = phase == RunPhase.DONE.name || phase == RunPhase.IDLE.name
        // DATA is accepted from ARMED on, because the clocks of the phones differ.
        if (phase == RunPhase.ARMED.name) mutableState.update { it.copy(tally = RunTally()) }
        if (!isStart && !isEnd) return
        mutableState.update { state ->
            if (state.isRunActive == isStart) return@update state
            val kind = if (isStart) ChatKind.RUN_STARTED else ChatKind.RUN_ENDED
            val line = ChatLine(0, kind, event.localTsMs, tally = state.tally.takeIf { isEnd })
            state.copy(isRunActive = isStart, tally = if (isEnd) RunTally() else state.tally).add(line)
        }
    }

    private fun ChatState.heard(
        originId: Int,
        atMs: Long,
        name: String? = null,
        rssiDbm: Int? = null,
    ): ChatState {
        if (originId == myId()) return this // Others relay our own HELLO back to us.
        val known = phones[originId]
        val newName = name?.takeIf { it.isNotBlank() } ?: known?.name
        return copy(phones = phones + (originId to ChatPhone(originId, newName, atMs, rssiDbm ?: known?.rssiDbm)))
    }

    /** Adds [line]; when a group is full its oldest line goes, so test traffic never pushes out chat. */
    private fun ChatState.add(line: ChatLine): ChatState {
        val isPerson = line.kind == ChatKind.PERSON
        val limit = if (isPerson) MAX_PERSON_LINES else MAX_TEST_LINES
        val next = ArrayList<ChatLine>(lines.size + 1)
        next += lines
        if (next.count { (it.kind == ChatKind.PERSON) == isPerson } >= limit) {
            next.removeAt(next.indexOfFirst { (it.kind == ChatKind.PERSON) == isPerson })
        }
        next += line.copy(id = nextLineId)
        return copy(lines = next, nextLineId = nextLineId + 1)
    }

    /** Limits of the kept lines. */
    companion object {
        /** Chat messages kept. */
        const val MAX_PERSON_LINES = 500

        /** Test messages and run markers kept. */
        const val MAX_TEST_LINES = 300
    }
}
