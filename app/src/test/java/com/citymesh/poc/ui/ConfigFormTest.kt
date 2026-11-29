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
    fun `out of range or non numeric values are invalid`() {
        val form = ConfigForm().with(ConfigForm.K, "9").with(ConfigForm.PACKET_SIZE, "abc")
        assertEquals(listOf(ConfigForm.K, ConfigForm.PACKET_SIZE), form.invalidFields())
        assertNull(form.toConfigOrNull())
    }
}
