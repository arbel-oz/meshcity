package com.citymesh.poc.run

import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunPhase
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
            advanceSec(300)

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

    private companion object {
        const val BASE_MS = 1_764_441_600_000
    }
}
