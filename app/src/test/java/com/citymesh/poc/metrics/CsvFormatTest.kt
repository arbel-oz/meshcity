package com.citymesh.poc.metrics

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.RunConfig
import java.io.File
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
        assertEquals(31, lines.size)
        assertEquals("# meta.formatVersion=1", lines[0])
        assertEquals("# meta.clockOffsetMs=null", lines[7])
        assertEquals("# meta.caps.phyCoded=false", lines[10])
        assertEquals("# config.secondaryPhy=2M", lines[14])
        assertEquals("# config.txPower=HIGH", lines[15])
        assertEquals("# config.minRssi=-127", lines[21])
        assertEquals("# config.resendMax=0", lines[27])
        assertEquals("# config.gpsLog=0", lines[28])
        assertEquals("# roster=1,2,3", lines[29])
        assertEquals(CsvFormat.COLUMNS, lines[30])
    }

    @Test
    fun `header matches the sample log of phone 1 line for line`() {
        val sample = File("../docs/samples/run_0001/run_0001_phone_01.csv").readLines()
        val expectedLines =
            sample.takeWhile { it.startsWith("# ") } + sample[sample.indexOfFirst { !it.startsWith("# ") }]
        val header =
            testHeader(runId = 1).copy(
                originId = 1,
                isCoordinator = true,
                clockOffsetMs = 12,
                capabilities = Capabilities(true, true, true, 1650),
                startAtMs = 1_764_441_615_000,
                config = RunConfig.DEFAULT.copy(messageCount = 3, k = 1),
                rosterIds = listOf(1, 2, 3),
            )
        assertEquals(expectedLines, CsvFormat.headerLines(header))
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
