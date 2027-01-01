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
    private val room = ChatRoom()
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
    fun `phones are nearby until they are silent too long`() {
        room.onChat(chat(1))
        room.log(data(1))
        val state = room.state.value
        assertEquals(listOf(2, 3, 4), state.phonesNearby(2_000).map { it.originId })
        assertEquals("Dana", state.phones[2]?.name)
        assertTrue(state.phonesNearby(60_000).isEmpty())
    }
}
