package com.citymesh.poc.chat

import com.citymesh.poc.contract.ChatContent
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.ReceivedChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRoomTest {
    private val room = ChatRoom(myId = { 1 })
    private val lines get() = room.state.value.lines

    private fun data(
        seq: Long,
        event: EventType = EventType.RECEIVED,
    ) = MeshEvent(1_000, event, PacketType.DATA, originId = 3, seq = seq, lastHopId = 4, hops = 1, rssi = -80)

    private fun chat(
        seq: Long,
        isMine: Boolean = false,
    ) = ReceivedChat.Message(2, seq, ChatContent("Dana", "hi $seq"), 0, null, 1_000, isMine)

    private fun phase(name: String) = MeshEvent(1_000, EventType.PHASE, detail = name)

    @Test
    fun `test packets become lines with their real numbers`() {
        room.log(data(12))
        room.log(data(12, EventType.DUPLICATE))
        val line = lines.single()
        assertEquals(ChatKind.TEST, line.kind)
        assertEquals(
            listOf(3L, 12L, 1L, -80L),
            listOf(line.originId, line.seq, line.hops, line.rssiDbm).map { "$it".toLong() },
        )
    }

    @Test
    fun `a relay of our message marks who has it`() {
        room.onChat(chat(7, isMine = true))
        repeat(2) { room.onChat(ReceivedChat.Relayed(PacketType.CHAT, 7, 5, 2_000)) }
        room.onChat(ReceivedChat.Relayed(PacketType.CHAT, 8, 6, 2_000))
        assertEquals(setOf(5), lines.single().heardByIds)
    }

    @Test
    fun `test traffic never pushes out chat`() {
        room.onChat(chat(1))
        repeat(ChatRoom.MAX_TEST_LINES + 50) { room.log(data(it + 1L)) }
        assertEquals(ChatRoom.MAX_TEST_LINES + 1, lines.size)
        assertEquals(ChatKind.PERSON, lines.first().kind)
        assertTrue(lines.zipWithNext().all { (a, b) -> a.id < b.id })
    }

    @Test
    fun `a run is marked once at each end`() {
        listOf("IDLE", "JOIN", "ARMED", "RUNNING late=500", "GRACE", "DONE", "IDLE").forEach { room.log(phase(it)) }
        assertEquals(listOf(ChatKind.RUN_STARTED, ChatKind.RUN_ENDED), lines.map { it.kind })
    }

    @Test
    fun `the end of a run counts only that run`() {
        room.log(phase("RUNNING"))
        room.log(data(1))
        room.log(phase("DONE"))
        room.log(phase("RUNNING"))
        room.log(data(1))
        room.log(data(2).copy(hops = 0))
        room.log(data(1, EventType.SENT))
        room.log(phase("DONE"))
        assertEquals(RunTally(sent = 1, received = 2, relayed = 1), lines.last().tally)
    }

    @Test
    fun `data that arrives before this phone starts is counted`() {
        room.log(phase("ARMED"))
        room.log(data(1))
        room.log(phase("RUNNING"))
        room.log(data(2))
        room.log(phase("DONE"))
        assertEquals(2, lines.last().tally?.received)
    }

    @Test
    fun `unread counts other people only`() {
        room.onChat(chat(1))
        val seen = lines.last().id
        room.onChat(chat(2))
        room.onChat(chat(3, isMine = true))
        room.log(data(1))
        assertEquals(1, room.state.value.unreadAfter(seen))
    }

    @Test
    fun `signal belongs to the phone heard last`() {
        room.log(data(1))
        val phones = room.state.value.phones
        assertEquals(-80, phones[4]?.rssiDbm)
        assertEquals(null, phones[3]?.rssiDbm)
    }

    @Test
    fun `this phone is not nearby itself`() {
        room.onChat(ReceivedChat.Relayed(PacketType.HELLO, 1, 1, 1_000))
        room.log(data(1).copy(lastHopId = 1))
        assertEquals(setOf(3), room.state.value.phones.keys)
    }

    @Test
    fun `phones are nearby until they are silent too long`() {
        room.onChat(chat(1))
        room.log(data(1))
        val state = room.state.value
        assertEquals(listOf(2, 3, 4), state.phonesNearby(2_000).map { it.originId })
        assertEquals("Dana", state.phones[2]?.name)
        assertTrue(state.phonesNearby(60_000).isEmpty())
    }
}
