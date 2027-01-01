package com.citymesh.poc.ui

import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.SecondaryPhy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigFormTest {
    @Test
    fun `default form gives the default config`() {
        assertEquals(RunConfig.DEFAULT, ConfigForm().toConfigOrNull())
    }

    @Test
    fun `edited fields and chips end up in the config`() {
        val config = ConfigForm().with(ConfigForm.K, "3").copy(secondaryPhy = SecondaryPhy.PHY_CODED).toConfigOrNull()
        assertEquals(3, config?.k)
        assertEquals(SecondaryPhy.PHY_CODED, config?.secondaryPhy)
    }

    @Test
    fun `queue repeats runs in order and names what changed`() {
        val queue = listOf(QueuedRun(RunConfig(k = 1), 2), QueuedRun(RunConfig(k = 3, burstMs = 500), 1))
        assertEquals(listOf(1, 1, 3), RunQueue.expand(queue).map { it.k })
        assertEquals("burstMs=500 k=3", RunQueue.describe(queue[1].config))
        assertEquals("", RunQueue.describe(RunConfig.DEFAULT))
    }

    @Test
    fun `run plan parses names and rejects mistakes`() {
        assertEquals(RunConfig.DEFAULT, RunPlan.parse("default"))
        val expected = RunConfig(k = 3, burstMs = 500, secondaryPhy = SecondaryPhy.PHY_1M)
        assertEquals(expected, RunPlan.parse("k=3,burstMs=500,secondaryPhy=1M"))
        listOf("k=9", "kk=3", "k", "", "secondaryPhy=3M").forEach { assertNull(it, RunPlan.parse(it)) }
    }

    @Test
    fun `resend and gps are off by default and can be switched on over adb`() {
        assertEquals(0, RunPlan.parse("k=3")?.resendMax)
        val config = RunPlan.parse("resendMax=2,gpsLog=1")
        assertEquals(RunConfig(resendMax = 2, gpsLog = 1), config)
        assertEquals("resendMax=2 gpsLog=1", RunQueue.describe(RunConfig(resendMax = 2, gpsLog = 1)))
        listOf("resendMax=4", "gpsLog=2").forEach { assertNull(it, RunPlan.parse(it)) }
    }

    @Test
    fun `out of range or non numeric values are invalid`() {
        val form = ConfigForm().with(ConfigForm.K, "9").with(ConfigForm.PACKET_SIZE, "abc")
        assertEquals(listOf(ConfigForm.K, ConfigForm.PACKET_SIZE), form.invalidFields())
        assertNull(form.toConfigOrNull())
    }
}
