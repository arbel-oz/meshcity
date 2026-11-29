package com.citymesh.poc.metrics

import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.PacketType
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvFormatTest {
    @Test
    fun `file name pads run and phone`() {
        assertEquals("run_0007_phone_03.csv", CsvFormat.fileName(7, 3))
    }

    @Test
    fun `header lines follow SPEC 8_1 order and values`() {
        val lines = CsvFormat.headerLines(testHeader())
        assertEquals(29, lines.size)
        assertEquals("# meta.formatVersion=1", lines[0])
        assertEquals("# meta.clockOffsetMs=null", lines[7])
        assertEquals("# meta.caps.phyCoded=false", lines[10])
        assertEquals("# config.secondaryPhy=2M", lines[14])
        assertEquals("# config.txPower=HIGH", lines[15])
        assertEquals("# config.minRssi=-127", lines[21])
        assertEquals("# roster=1,2,3", lines[27])
        assertEquals(CsvFormat.COLUMNS, lines[28])
    }

    @Test
    fun `row leaves null fields empty`() {
        val event =
            MeshEvent(
                localTsMs = 10,
                event = EventType.RECEIVED,
                type = PacketType.DATA,
                originId = 3,
                seq = 42,
                lastHopId = 5,
                ttl = 6,
                hops = 1,
                rssi = -70,
                sentAt = 9,
            )
        assertEquals("10,RECEIVED,DATA,3,42,5,6,1,-70,9,,", CsvFormat.row(event))
    }

    @Test
    fun `commas in detail are replaced`() {
        val event = MeshEvent(localTsMs = 1, event = EventType.ADV_ERROR, detail = "a,b")
        assertEquals("1,ADV_ERROR,,,,,,,,,,a;b", CsvFormat.row(event))
    }
}
