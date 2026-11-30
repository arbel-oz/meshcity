package com.citymesh.poc.run

import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.DeviceSettings
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEngineApi
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunControllerApi
import com.citymesh.poc.contract.RunHeader
import com.citymesh.poc.contract.RunLog
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunState
import com.citymesh.poc.metrics.CsvFormat
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Run lifecycle of SPEC §7: JOIN → ARMED → RUNNING → GRACE → DONE, for coordinator and
 * participants. All state changes run in [scope], which must be single-threaded
 * (`limitedParallelism(1)`); every public call only launches into it. [clockSync] must not block
 * this scope: its query has to switch to an IO dispatcher itself.
 */
class RunController(
    private val engine: MeshEngineApi,
    private val runLog: RunLog,
    private val eventSink: EventSink,
    private val settings: DeviceSettings,
    private val clock: Clock,
    private val random: Random,
    private val device: DeviceInfo,
    private val clockSync: ClockSync,
    private val scope: CoroutineScope,
) : RunControllerApi {
    private val mutableState = MutableStateFlow(RunState())
    override val state: StateFlow<RunState> = mutableState.asStateFlow()

    private val traffic = TrafficGenerator(random)
    private var roster: Roster? = null
    private var phaseJob: Job? = null
    private var helloJob: Job? = null
    private var syncJob: Job? = null

    private companion object {
        const val EXTRA_HELLOS = 5
    }

    private val phase: RunPhase get() = state.value.phase
    private val isIdle: Boolean get() = phase == RunPhase.IDLE || phase == RunPhase.DONE

    override fun setCoordinator(enabled: Boolean) {
        scope.launch { if (isIdle) mutableState.update { it.copy(isCoordinator = enabled) } }
    }

    override fun setReady(ready: Boolean) {
        scope.launch { mutableState.update { it.copy(isReady = ready) } }
    }

    override fun newRun(config: RunConfig) {
        scope.launch {
            val me = settings.originId ?: return@launch
            if (!isIdle || !state.value.isCoordinator) return@launch
            val runId = settings.lastRunId + 1
            settings.lastRunId = runId
            roster = Roster(me)
            enter(RunPhase.JOIN, runId = runId, config = config, roster = emptyList())
            engine.sendControl(runId, ControlMessage.Join)
            startHellos(runId)
            phaseJob =
                scope.launch {
                    delay(Constants.JOIN_WINDOW_SEC * 1_000L)
                    sendStart(runId, config)
                }
        }
    }

    override fun onControlReceived(received: ReceivedControl) {
        scope.launch {
            when (received) {
                is ReceivedControl.Hello -> onHello(received)
                is ReceivedControl.Control -> onControl(received)
            }
        }
    }

    private fun onHello(hello: ReceivedControl.Hello) {
        if (phase == RunPhase.JOIN && state.value.isCoordinator && hello.runId == state.value.runId) {
            roster?.add(hello.originId)
        }
    }

    private fun onControl(control: ReceivedControl.Control) {
        if (state.value.isCoordinator) return
        when (val message = control.message) {
            ControlMessage.Join ->
                if (isIdle && state.value.isReady && settings.originId != null) {
                    enter(RunPhase.JOIN, runId = control.runId, config = null, roster = emptyList())
                    startHellos(control.runId)
                }
            is ControlMessage.Start ->
                if (phase == RunPhase.JOIN && control.runId == state.value.runId) onStart(control.runId, message)
        }
    }

    private fun onStart(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        helloJob?.cancel()
        val me = settings.originId ?: return
        if (me !in start.rosterIds) {
            enter(RunPhase.IDLE, runId = null, config = null, roster = emptyList())
            return
        }
        arm(runId, start)
    }

    private fun sendStart(
        runId: Int,
        config: RunConfig,
    ) {
        helloJob?.cancel()
        val members = roster ?: return
        val offset = state.value.clockOffsetMs ?: 0
        val startAtMs = clock.nowMs() + offset + Constants.START_DELAY_SEC * 1_000L
        val start = ControlMessage.Start(startAtMs, config, members.mask)
        engine.sendControl(runId, start)
        phaseJob = null // we are running inside it; arm() starts the next one
        arm(runId, start)
    }

    private fun startHellos(runId: Int) {
        helloJob?.cancel()
        syncJob?.cancel()
        mutableState.update { it.copy(clockOffsetMs = null) }
        // Clock sync runs next to the HELLOs: offline it can take 6 s, which must not delay joining.
        syncJob =
            scope.launch {
                val offset = clockSync.measureOffsetMs()
                mutableState.update { it.copy(clockOffsetMs = offset) }
            }
        helloJob =
            scope.launch {
                // HELLOs until START arrives; a little longer than the JOIN window as a bound.
                repeat(Constants.JOIN_WINDOW_SEC / Constants.HELLO_INTERVAL_SEC + EXTRA_HELLOS) {
                    engine.sendHello(runId)
                    delay(Constants.HELLO_INTERVAL_SEC * 1_000L)
                }
                if (phase == RunPhase.JOIN && !state.value.isCoordinator) {
                    enter(RunPhase.IDLE, runId = null, config = null, roster = emptyList())
                }
            }
    }

    private fun arm(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        val me = settings.originId ?: return
        val config = start.config
        engine.beginRun(runId, config)
        runLog.openRun(
            RunHeader(
                formatVersion = CsvFormat.FORMAT_VERSION,
                appVersionCode = device.appVersionCode,
                runId = runId,
                originId = me,
                isCoordinator = state.value.isCoordinator,
                model = device.model,
                androidSdk = device.androidSdk,
                clockOffsetMs = state.value.clockOffsetMs,
                capabilities = device.capabilities,
                startAtMs = start.startAtMs,
                config = config,
                rosterIds = start.rosterIds,
            ),
        )
        enter(RunPhase.ARMED, runId = runId, config = config, roster = start.rosterIds)
        val localStart = start.startAtMs - (state.value.clockOffsetMs ?: 0)
        phaseJob?.cancel()
        phaseJob = scope.launch { runPhases(runId, config, localStart) }
    }

    private suspend fun runPhases(
        runId: Int,
        config: RunConfig,
        localStartMs: Long,
    ) {
        val waitMs = localStartMs - clock.nowMs()
        if (waitMs > 0) delay(waitMs)
        val lateMs = -waitMs
        enter(RunPhase.RUNNING, detail = if (lateMs > 0) "RUNNING late=$lateMs" else null)
        for (seq in 1..config.messageCount) {
            delay(traffic.nextIntervalMs(config.rateMilliPerSec, config.rateJitterPct))
            engine.sendData(runId, seq.toLong())
        }
        enter(RunPhase.GRACE)
        delay(config.graceSec * 1_000L)
        enter(RunPhase.DONE)
        engine.endRun()
        runLog.closeRun()
        enter(RunPhase.IDLE, runId = null, config = null, roster = emptyList())
    }

    private fun enter(
        next: RunPhase,
        runId: Int? = state.value.runId,
        config: RunConfig? = state.value.config,
        roster: List<Int> = state.value.rosterIds,
        detail: String? = null,
    ) {
        mutableState.update { it.copy(phase = next, runId = runId, config = config, rosterIds = roster) }
        eventSink.log(MeshEvent(localTsMs = clock.nowMs(), event = EventType.PHASE, detail = detail ?: next.name))
    }
}
