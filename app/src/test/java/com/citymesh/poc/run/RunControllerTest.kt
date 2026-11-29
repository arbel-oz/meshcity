package com.citymesh.poc.run

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunPhase
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RunControllerTest {
    private val engine = FakeEngine()
    private val runLog = FakeRunLog()
    private val phases = mutableListOf<String>()
    private val config = RunConfig(rateMilliPerSec = 1_000, rateJitterPct = 0, messageCount = 3, graceSec = 30)

    private fun TestScope.controller(
        myId: Int,
        offsetMs: Long? = 0,
    ): RunController {
        val clock = Clock { BASE_MS + testScheduler.currentTime }
        return RunController(
            engine = engine,
            runLog = runLog,
            eventSink = EventSink { e: MeshEvent -> phases += e.detail.orEmpty() },
            settings = MemorySettings(originId = myId),
            clock = clock,
            random = Random(1),
            device = DeviceInfo("test", 34, 1, Capabilities(true, true, true, 1650)),
            clockSync = ClockSync { offsetMs?.let { SntpSample(0, it, it, 0) } },
            scope = backgroundScope,
        )
    }

    @Test
    fun `coordinator runs the whole lifecycle`() =
        runTest {
            val c = controller(myId = 1)
            c.setCoordinator(true)
            c.newRun(config)
            runCurrent()
            assertEquals(ControlMessage.Join, engine.controls.first())
            assertEquals(RunPhase.JOIN, c.state.value.phase)
            c.onControlReceived(ReceivedControl.Hello(1, 3, HELLO))
            c.onControlReceived(ReceivedControl.Hello(9, 4, HELLO)) // other run: ignored
            advanceTimeBy(20_001)
            val start = engine.controls.last() as ControlMessage.Start
            assertEquals(listOf(1, 3), start.rosterIds)
            assertEquals(BASE_MS + 20_000 + 15_000, start.startAtMs)
            assertEquals(RunPhase.ARMED, c.state.value.phase)
            assertEquals("beginRun 1", engine.calls.last())
            assertEquals(1, runLog.headers.single().runId)
            advanceTimeBy(15_000 + 3_000 + 1)
            assertEquals(listOf(1L, 2L, 3L), engine.dataSeqs)
            assertEquals(RunPhase.GRACE, c.state.value.phase)
            advanceTimeBy(30_000)
            assertEquals(RunPhase.IDLE, c.state.value.phase)
            assertEquals("endRun", engine.calls.last())
            assertEquals(1, runLog.closed)
            assertEquals(listOf("JOIN", "ARMED", "RUNNING", "GRACE", "DONE", "IDLE"), phases)
        }

    @Test
    fun `participant joins and arms when in the roster`() =
        runTest {
            val c = controller(myId = 2, offsetMs = 1_000)
            c.onControlReceived(ReceivedControl.Control(5, 1, ControlMessage.Join))
            runCurrent()
            assertEquals(RunPhase.JOIN, c.state.value.phase)
            assertTrue("hello 5" in engine.calls)
            val startAt = BASE_MS + 1_000 + 10_000 // corrected time, 10 s ahead
            c.onControlReceived(ReceivedControl.Control(5, 1, ControlMessage.Start(startAt, config, 0b011)))
            runCurrent()
            assertEquals(RunPhase.ARMED, c.state.value.phase)
            assertEquals(1_000L, runLog.headers.single().clockOffsetMs)
            advanceTimeBy(9_999)
            assertEquals(RunPhase.ARMED, c.state.value.phase)
            advanceTimeBy(2)
            assertEquals(RunPhase.RUNNING, c.state.value.phase)
        }

    @Test
    fun `participant not in the roster goes back to idle`() =
        runTest {
            val c = controller(myId = 4)
            c.onControlReceived(ReceivedControl.Control(5, 1, ControlMessage.Join))
            runCurrent()
            c.onControlReceived(ReceivedControl.Control(5, 1, ControlMessage.Start(BASE_MS, config, 0b011)))
            runCurrent()
            assertEquals(RunPhase.IDLE, c.state.value.phase)
            assertTrue(runLog.headers.isEmpty())
        }

    @Test
    fun `phone that is not ready ignores join`() =
        runTest {
            val c = controller(myId = 2)
            c.setReady(false)
            c.onControlReceived(ReceivedControl.Control(5, 1, ControlMessage.Join))
            runCurrent()
            assertEquals(RunPhase.IDLE, c.state.value.phase)
        }

    @Test
    fun `late start is logged with its delay`() =
        runTest {
            val c = controller(myId = 2)
            c.onControlReceived(ReceivedControl.Control(5, 1, ControlMessage.Join))
            runCurrent()
            c.onControlReceived(ReceivedControl.Control(5, 1, ControlMessage.Start(BASE_MS - 500, config, 0b010)))
            runCurrent()
            assertTrue(phases.any { it == "RUNNING late=500" })
        }

    private companion object {
        const val BASE_MS = 1_764_441_600_000
        val HELLO =
            com.citymesh.poc.contract
                .HelloInfo(Capabilities(true, true, true, 0), 4, 1)
    }
}
