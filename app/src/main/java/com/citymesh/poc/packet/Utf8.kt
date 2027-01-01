package com.citymesh.poc.packet

/** Cuts [text] to [maxBytes] UTF-8 bytes without splitting a character. */
internal fun trimUtf8(
    text: String,
    maxBytes: Int,
): String {
    // Every char needs at least one byte, so a long paste is cut once before the exact loop.
    var end = minOf(text.length, maxBytes)
    if (end in 1..<text.length && text[end - 1].isHighSurrogate()) end--
    while (text.substring(0, end).toByteArray(Charsets.UTF_8).size > maxBytes) {
        end = text.offsetByCodePoints(end, -1)
    }
    return text.substring(0, end)
}
