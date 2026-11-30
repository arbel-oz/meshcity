package com.citymesh.poc.metrics

import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class EventLoggerTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `writes header and rows only while a run is open`() =
        runTest {
            val logger = EventLogger(folder.root, backgroundScope, onError = { throw it })
            logger.log(MeshEvent(localTsMs = 1, event = EventType.STATS, queueDepth = 0))
            logger.openRun(testHeader(runId = 7))
            logger.log(MeshEvent(localTsMs = 2, event = EventType.PHASE, detail = "ARMED"))
            logger.closeRun()
            logger.log(MeshEvent(localTsMs = 3, event = EventType.PHASE, detail = "DONE"))
            runCurrent()
            val lines = folder.root.resolve("run_0007_phone_03.csv").readLines()
            assertEquals(30, lines.size)
            assertEquals("2,PHASE,,,,,,,,,,ARMED", lines.last())
            assertTrue(lines.none { it.startsWith("1,") || it.startsWith("3,") })
        }
}
