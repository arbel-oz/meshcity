package com.citymesh.poc.packet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadPatternTest {
    @Test
    fun `first byte follows the SPEC formula`() {
        assertEquals(0x9f.toByte(), PayloadPattern.fill(originId = 3, seq = 42, length = 1)[0])
    }

    @Test
    fun `pattern of another seq does not match`() {
        assertFalse(PayloadPattern.matches(3, 43, PayloadPattern.fill(3, 42, 201)))
        assertTrue(PayloadPattern.matches(3, 42, PayloadPattern.fill(3, 42, 201)))
    }
}
