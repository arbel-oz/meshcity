package com.citymesh.poc.packet

import com.citymesh.poc.contract.ChatContent
import com.citymesh.poc.contract.Constants
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Encodes and decodes the CHAT payload: two length-prefixed UTF-8 strings. See SPEC §4.5. */
object ChatPayload {
    private const val MIN_LENGTH = Constants.MIN_PACKET_SIZE - Constants.HEADER_SIZE

    /** Returns the payload for [content]; both strings are cleaned and cut to their limits. */
    fun encode(content: ChatContent): ByteArray {
        val name = HelloPayload.trimName(clean(content.name)).toByteArray(Charsets.UTF_8)
        val text = trimText(clean(content.text)).toByteArray(Charsets.UTF_8)
        val length = maxOf(MIN_LENGTH, 2 + name.size + text.size)
        val buffer = ByteBuffer.allocate(length).order(ByteOrder.BIG_ENDIAN)
        buffer.putU8(name.size)
        buffer.put(name)
        buffer.putU8(text.size)
        buffer.put(text)
        return buffer.array()
    }

    /** Decodes a CHAT payload; null if a length is wrong or the text is blank. */
    fun decode(payload: ByteArray): ChatContent? {
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        val name = getString(buffer, Constants.MAX_NAME_BYTES) ?: return null
        val text = getString(buffer, Constants.MAX_CHAT_BYTES) ?: return null
        return if (text.isBlank()) null else ChatContent(name, text)
    }

    /** Cuts [text] to [Constants.MAX_CHAT_BYTES] UTF-8 bytes without splitting a character. */
    fun trimText(text: String): String = trimUtf8(text, Constants.MAX_CHAT_BYTES)

    private fun getString(
        buffer: ByteBuffer,
        maxBytes: Int,
    ): String? {
        if (!buffer.hasRemaining()) return null
        val length = buffer.getU8()
        if (length > maxBytes || length > buffer.remaining()) return null
        return clean(ByteArray(length).also { buffer.get(it) }.toString(Charsets.UTF_8))
    }

    // Line breaks and direction overrides could make one message look like another phone's line.
    private fun clean(text: String): String =
        text
            .map { if (it.isISOControl() || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069') ' ' else it }
            .joinToString("")
            .trim()
}
