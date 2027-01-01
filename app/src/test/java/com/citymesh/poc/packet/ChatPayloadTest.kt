package com.citymesh.poc.packet

import com.citymesh.poc.contract.ChatContent
import com.citymesh.poc.contract.Constants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPayloadTest {
    private fun roundTrip(
        name: String,
        text: String,
    ) = ChatPayload.decode(ChatPayload.encode(ChatContent(name, text)))

    @Test
    fun `short and Hebrew texts survive a round trip`() {
        assertEquals(ChatContent("A", "k"), roundTrip("A", "k"))
        assertEquals(ChatContent("נועם", "שלום 👋"), roundTrip("נועם", "שלום 👋"))
    }

    @Test
    fun `longest name and text fit in one packet`() {
        val payload = ChatPayload.encode(ChatContent("n".repeat(100), "א".repeat(500)))
        assertTrue(payload.size + Constants.HEADER_SIZE <= Constants.MAX_PACKET_SIZE)
        assertEquals("א".repeat(Constants.MAX_CHAT_BYTES / 2), ChatPayload.decode(payload)?.text)
    }

    @Test
    fun `an emoji is never cut in half`() {
        assertEquals("a".repeat(174), ChatPayload.trimText("a".repeat(174) + "👋"))
    }

    @Test
    fun `line breaks and direction overrides are removed`() {
        assertEquals("a b c", roundTrip("A", "a\nb\u202Ec")?.text)
    }

    @Test
    fun `wrong lengths and blank text are rejected`() {
        assertNull(ChatPayload.decode(ByteArray(0)))
        assertNull(ChatPayload.decode(byteArrayOf(9, 1, 2)))
        assertNull(ChatPayload.decode(byteArrayOf(0, 5, 65)))
        assertNull(roundTrip("A", "  "))
    }
}
