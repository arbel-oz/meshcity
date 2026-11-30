package com.citymesh.poc.ui

import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpectedCountTest {
    @Test
    fun `expected is other phones times message count`() {
        val run = RunState(rosterIds = listOf(1, 2, 3), config = RunConfig(messageCount = 100))
        assertEquals(200, expectedReceived(run))
    }

    @Test
    fun `no run gives null`() {
        assertNull(expectedReceived(RunState()))
    }
}
