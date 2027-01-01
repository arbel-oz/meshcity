package com.citymesh.poc.run

import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.OriginResult
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RunControllerTest {
    private val config = RunConfig(rateMilliPerSec = 1_000, rateJitterPct = 0, messageCount = 3, graceSec = 10)

    private fun TestScope.mesh(lossPct: Int = 0) =
        FakeMesh(backgroundScope, { BASE_MS + testScheduler.currentTime }, lossPct)

    private fun TestScope.advanceSec(seconds: Int) {
        advanceTimeBy(seconds * 1_000L)
        runCurrent()
    }

    private fun FakeMesh.Phone.phaseTimes(phase: String): List<Long> =
        phases.filter { it.first.startsWith(phase) }.map { it.second }

    @Test
    fun `one phone runs three configs on fourteen others`() =
        runTest {
            val mesh = mesh(lossPct = 30)
            val coordinator = mesh.add(1, isCoordinator = true)
            // Clocks are wrong by −35 s to +30 s and nobody has internet.
            val others = (2..15).map { mesh.add(it, clockErrorMs = (it - 9) * 5_000L) }
            advanceSec(60)
            assertEquals(
                (2..15).toList(),
                coordinator.controller.state.value.phones
                    .map { it.originId },
            )

            val configs = listOf(config.copy(k = 1), config.copy(k = 2, burstMs = 500), config.copy(k = 4))
            coordinator.controller.startRuns(configs)
            advanceSec(420)

            mesh.phones.forEach { phone ->
                assertEquals(configs, phone.engine.configs)
                assertEquals(listOf(1, 2, 3), phone.runLog.headers.map { it.runId })
                assertEquals(
                    (1..15).toList(),
                    phone.runLog.headers
                        .last()
                        .rosterIds,
                )
                assertEquals(3, phone.runLog.closed)
                assertEquals(9, phone.engine.dataSeqs.size)
                assertEquals(RunPhase.IDLE, phone.controller.state.value.phase)
            }
            others.forEach { phone ->
                phone.phaseTimes("RUNNING").zip(coordinator.phaseTimes("RUNNING")).forEach { (mine, reference) ->
                    assertTrue("started ${mine - reference} ms off", mine - reference in 0..500)
                }
            }
            assertFalse(coordinator.controller.state.value.isSessionActive)
            // Every phone's result arrived after every run, including both pages.
            assertEquals(listOf(1, 2, 3), coordinator.summaries.map { it.runId })
            coordinator.summaries.forEach { summary ->
                assertEquals(emptyList<Int>(), summary.missingResultIds)
                assertEquals(
                    (1..15).toList(),
                    summary.phoneResults
                        .map { (id, r) ->
                            r.relayed.also { assertEquals(id, it) }
                        }.sorted(),
                )
                assertEquals(100.0, summary.deliveryPct!!, 0.0)
            }
        }

    @Test
    fun `position is logged only in runs with gpsLog and ends with the run or STOP`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config))
            advanceSec(60)
            mesh.phones.forEach { assertFalse("start" in it.locationCalls) }
            coordinator.controller.startRuns(listOf(config.copy(gpsLog = 1)))
            advanceSec(60)
            mesh.phones.forEach { assertEquals(listOf("start", "stop"), it.locationCalls.takeLast(2)) }
            coordinator.controller.startRuns(listOf(config.copy(gpsLog = 1, messageCount = 1_000)))
            advanceSec(40)
            mesh.phones.forEach { assertEquals("start", it.locationCalls.last()) }
            coordinator.controller.stopRuns()
            advanceSec(30)
            mesh.phones.forEach { assertEquals("stop", it.locationCalls.last()) }
        }

    @Test
    fun `lifecycle phases are logged in order`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config))
            advanceSec(60)
            val expected = listOf("JOIN", "ARMED", "RUNNING", "GRACE", "DONE", "IDLE")
            mesh.phones.forEach { phone -> assertEquals(expected, phone.phases.map { it.first.substringBefore(' ') }) }
        }

    @Test
    fun `stop ends the run everywhere and drops the queue`() =
        runTest {
            val mesh = mesh(lossPct = 30)
            val coordinator = mesh.add(1, isCoordinator = true)
            (2..15).forEach { mesh.add(it) }
            advanceSec(60)
            coordinator.controller.startRuns(List(3) { config.copy(messageCount = 1_000) })
            advanceSec(60)
            assertTrue(mesh.phones.all { it.controller.state.value.phase == RunPhase.RUNNING })
            coordinator.controller.stopRuns()
            advanceSec(25)
            mesh.phones.forEach { phone ->
                assertEquals(RunPhase.IDLE, phone.controller.state.value.phase)
                assertEquals(1, phone.phaseTimes("STOPPED").size)
                assertEquals(1, phone.runLog.closed)
            }
            advanceSec(120)
            assertEquals(1, coordinator.runLog.headers.size)
        }

    @Test
    fun `phone that missed stop is stopped by the next join`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            val other = mesh.add(2)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config.copy(messageCount = 1_000)))
            advanceSec(40)
            other.isOnline = false
            coordinator.controller.stopRuns()
            advanceSec(30)
            assertEquals(RunPhase.RUNNING, other.controller.state.value.phase)
            other.isOnline = true
            coordinator.controller.startRuns(listOf(config))
            advanceSec(60)
            assertEquals(listOf(1, 2), other.runLog.headers.map { it.runId })
            assertEquals(
                3,
                other.engine.dataSeqs
                    .takeLast(3)
                    .size,
            )
            assertEquals(RunPhase.IDLE, other.controller.state.value.phase)
        }

    @Test
    fun `missing phone holds the run until it is skipped`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            val lost = mesh.add(3)
            advanceSec(15)
            lost.isOnline = false
            coordinator.controller.startRuns(listOf(config))
            advanceSec(60)
            assertEquals(RunPhase.JOIN, coordinator.controller.state.value.phase)
            assertEquals(listOf(3), coordinator.controller.state.value.waitingForIds)
            assertTrue(
                coordinator.controller.state.value.phones
                    .single { it.originId == 3 }
                    .isMissing,
            )
            coordinator.controller.startWithoutMissing()
            advanceSec(60)
            assertEquals(
                listOf(1, 2),
                coordinator.runLog.headers
                    .single()
                    .rosterIds,
            )
        }

    @Test
    fun `phone lost during the run is reported as missing its result`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            val lost = mesh.add(3)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config))
            advanceSec(25)
            lost.isOnline = false
            advanceSec(150)
            assertEquals(listOf(3), coordinator.summaries.single().missingResultIds)
            assertFalse(coordinator.controller.state.value.isSessionActive)
        }

    @Test
    fun `coordinator that restarts during a run stops the others`() =
        runTest {
            val mesh = mesh()
            val job = Job()
            val firstScope = CoroutineScope(backgroundScope.coroutineContext + job)
            val coordinator = mesh.add(1, isCoordinator = true, scope = firstScope)
            val other = mesh.add(2)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config.copy(messageCount = 10_000)))
            advanceSec(40)
            assertEquals(RunPhase.RUNNING, other.controller.state.value.phase)
            job.cancel()
            coordinator.isOnline = false
            val restarted = mesh.add(1, settings = coordinator.settings)
            advanceSec(20)
            assertEquals(RunPhase.IDLE, other.controller.state.value.phase)
            restarted.controller.startRuns(listOf(config))
            advanceSec(60)
            assertEquals(listOf(1, 2), other.runLog.headers.map { it.runId })
        }

    @Test
    fun `phones that take part are not missing during or right after a run`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config.copy(messageCount = 200)))
            repeat(300) {
                advanceSec(1)
                val missing =
                    coordinator.controller.state.value.phones
                        .filter { it.isMissing }
                assertTrue("missing after $it s", missing.isEmpty())
            }
        }

    @Test
    fun `phone with another app version that appears during join is not added`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config))
            runCurrent()
            mesh.add(3, appVersionCode = 9)
            advanceSec(20)
            assertEquals(listOf(3), coordinator.controller.state.value.waitingForIds)
            coordinator.controller.startWithoutMissing()
            advanceSec(5)
            assertEquals(
                listOf(1, 2),
                coordinator.runLog.headers
                    .single()
                    .rosterIds,
            )
        }

    @Test
    fun `phone switched off by the coordinator stays out`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            val excluded = mesh.add(3)
            advanceSec(15)
            coordinator.controller.setExpected(3, false)
            coordinator.controller.startRuns(listOf(config))
            advanceSec(60)
            assertEquals(
                listOf(1, 2),
                coordinator.runLog.headers
                    .single()
                    .rosterIds,
            )
            assertTrue(excluded.runLog.headers.isEmpty())
            assertEquals(RunPhase.IDLE, excluded.controller.state.value.phase)
            assertFalse(excluded.controller.state.value.isOtherRunActive)
        }

    @Test
    fun `phone left out of a run knows until its end or STOP that it is on`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2)
            val excluded = mesh.add(3)
            advanceSec(15)
            coordinator.controller.setExpected(3, false)
            coordinator.controller.startRuns(listOf(config.copy(messageCount = 60)))
            advanceSec(40)
            assertEquals(RunPhase.RUNNING, coordinator.controller.state.value.phase)
            assertTrue(excluded.controller.state.value.isOtherRunActive)
            coordinator.controller.stopRuns()
            advanceSec(5)
            assertFalse(excluded.controller.state.value.isOtherRunActive)
        }

    @Test
    fun `run number continues above every phone`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            mesh.add(2, lastRunId = 22)
            advanceSec(15)
            coordinator.controller.startRuns(listOf(config))
            advanceSec(30)
            assertEquals(
                23,
                coordinator.runLog.headers
                    .single()
                    .runId,
            )
        }

    @Test
    fun `two phones with one number block the start`() =
        runTest {
            val mesh = mesh()
            val coordinator = mesh.add(1, isCoordinator = true)
            val first = mesh.add(2, installId = 100)
            mesh.add(2, installId = 200)
            advanceSec(30)
            assertTrue(
                coordinator.controller.state.value.phones
                    .single()
                    .hasNumberConflict,
            )
            assertTrue(first.controller.state.value.hasOwnNumberConflict)
            coordinator.controller.startRuns(listOf(config))
            advanceSec(5)
            assertEquals(RunPhase.IDLE, coordinator.controller.state.value.phase)
        }

    @Test
    fun `late result of the last run does not move the start of the next`() =
        runTest {
            val phone = mesh().add(2)

            fun receive(
                runId: Int,
                originId: Int,
                message: ControlMessage,
                sentAt: Long,
            ) = phone.controller.onControlReceived(
                ReceivedControl.Control(runId, originId, message, sentAt, phone.clock.nowMs()),
            )
            receive(6, 1, ControlMessage.Join(0, 0), BASE_MS)
            receive(6, 1, ControlMessage.Start(BASE_MS + 15_000, config, 0b11), BASE_MS)
            // Phone 3's clock is 9 s slow; its result of run 5 arrives late through a relay.
            val result = RunResult(0, 0, 0, 0, 0, 0, 0, List(8) { OriginResult() })
            receive(5, 3, ControlMessage.Result(0, result), BASE_MS - 9_000)
            advanceSec(16)
            assertEquals(listOf(BASE_MS + 15_000), phone.phaseTimes("RUNNING"))
        }

    @Test
    fun `start that arrives after stop is ignored`() =
        runTest {
            val phone = mesh().add(2)

            fun receive(message: ControlMessage) =
                phone.controller.onControlReceived(ReceivedControl.Control(5, 1, message, BASE_MS, BASE_MS))
            receive(ControlMessage.Stop)
            receive(ControlMessage.Start(BASE_MS + 15_000, config, 0b11))
            advanceSec(1)
            assertEquals(RunPhase.IDLE, phone.controller.state.value.phase)
        }

    /**
     * Half of all control messages are lost and the rest take up to 5 s. Single phones may then miss
     * a START or a result, but nobody may start at a wrong time, hang or block the queue.
     */
    @Test
    fun `slow and very lossy control messages never break a session`() =
        runTest {
            var missedRuns = 0
            var missedResults = 0
            for (seed in 1..SEEDS) {
                val job = Job()
                val scope = CoroutineScope(backgroundScope.coroutineContext + job)
                val mesh = FakeMesh(scope, { BASE_MS + testScheduler.currentTime }, 50, 5_000, seed)
                val coordinator = mesh.add(1, isCoordinator = true)
                (2..15).forEach { mesh.add(it, clockErrorMs = (it - 8) * 7_000L) }
                advanceSec(120)
                coordinator.controller.startRuns(listOf(config.copy(k = 1), config.copy(k = 3)))
                advanceSec(420)
                val reference = startTimes(coordinator)
                assertEquals("seed $seed", 2, coordinator.summaries.size)
                assertFalse("seed $seed", coordinator.controller.state.value.isSessionActive)
                mesh.phones.forEach { phone ->
                    assertEquals("seed $seed", RunPhase.IDLE, phone.controller.state.value.phase)
                    startTimes(phone).forEach { (runId, startMs) ->
                        assertTrue("seed $seed", startMs - reference.getValue(runId) in 0..5_000)
                    }
                    missedRuns += 2 - phone.runLog.headers.size
                }
                missedResults += coordinator.summaries.sumOf { it.missingResultIds.size }
                job.cancel()
            }
            val phoneRuns = SEEDS * 14 * 2
            assertTrue("missed runs: $missedRuns of $phoneRuns", missedRuns < phoneRuns / 50)
            assertTrue("missed results: $missedResults of $phoneRuns", missedResults < phoneRuns / 20)
        }

    private fun startTimes(phone: FakeMesh.Phone): Map<Int, Long> =
        phone.runLog.headers
            .map { it.runId }
            .zip(phone.phaseTimes("RUNNING"))
            .toMap()

    private companion object {
        const val SEEDS = 40
        const val BASE_MS = 1_764_441_600_000
    }
}
