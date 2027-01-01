package com.citymesh.poc.run

import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.DeviceSettings
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.HelloStatus
import com.citymesh.poc.contract.LocationLog
import com.citymesh.poc.contract.MeshEngineApi
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunControllerApi
import com.citymesh.poc.contract.RunHeader
import com.citymesh.poc.contract.RunLog
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunResult
import com.citymesh.poc.contract.RunResultSource
import com.citymesh.poc.contract.RunState
import com.citymesh.poc.contract.RunSummary
import com.citymesh.poc.metrics.CsvFormat
import com.citymesh.poc.metrics.ResultAnalyzer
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
 * participants. The coordinator works through a queue of runs in one coroutine ([coordinate]);
 * participants only react to its packets. All state changes run in [scope], which must be
 * single-threaded (`limitedParallelism(1)`); every public call only launches into it. [clockSync]
 * must not block this scope: its query has to switch to an IO dispatcher itself.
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
    private val batteryPct: () -> Int?,
    private val resultSource: RunResultSource,
    private val locationLog: LocationLog,
    private val onSummary: (RunSummary) -> Unit,
    private val scope: CoroutineScope,
) : RunControllerApi {
    private val mutableState = MutableStateFlow(RunState(isCoordinator = settings.isCoordinator))
    override val state: StateFlow<RunState> = mutableState.asStateFlow()

    private val traffic = TrafficGenerator(random)
    private val phones = PhoneRegistry(device.appVersionCode)
    private val meshClock = MeshClock()

    // Coordinator
    private var roster: Roster? = null
    private var sessionJob: Job? = null
    private var repeatJob: Job? = null // repeats START or STOP
    private var isSkippingMissing = false
    private var stoppedRunId = 0
    private var results: ResultInbox? = null

    // Participant
    private var joinJob: Job? = null
    private var runJob: Job? = null
    private var lastJoinAtMs = 0L
    private var isHeard = false
    private val lastResultSentMs = mutableMapOf<Int, Long>() // by page

    // Both
    private var syncJob: Job? = null
    private var otherRunJob: Job? = null // waits for the end of a run without this phone
    private var otherRunId: Int? = null
    private var endedRunId: Int? = null
    private var ownResult: Pair<Int, RunResult>? = null
    private var idleSinceMs = clock.nowMs()
    private var ownConflictUntilMs = 0L

    private val phase: RunPhase get() = state.value.phase
    private val isIdle: Boolean get() = phase == RunPhase.IDLE || phase == RunPhase.DONE
    private val isCoordinator: Boolean get() = state.value.isCoordinator

    init {
        scope.launch { announcePresence() }
        scope.launch { stopInterruptedRun() }
        scope.launch {
            while (true) {
                refreshPhones()
                delay(PHONES_REFRESH_MS)
            }
        }
    }

    override fun setCoordinator(enabled: Boolean) {
        scope.launch {
            if (!isIdle || state.value.isSessionActive) return@launch
            settings.isCoordinator = enabled
            mutableState.update { it.copy(isCoordinator = enabled) }
        }
    }

    override fun setExpected(
        originId: Int,
        expected: Boolean,
    ) {
        scope.launch {
            phones.setExpected(originId, expected)
            if (!expected && phase == RunPhase.JOIN) roster?.remove(originId)
            refreshPhones()
        }
    }

    override fun startRuns(configs: List<RunConfig>) {
        scope.launch {
            refreshPhones()
            val current = state.value
            val isBlocked = current.hasOwnNumberConflict || current.phones.any { it.isBlocking }
            if (!isCoordinator || current.isSessionActive || !isIdle || isBlocked) return@launch
            if (configs.isEmpty() || settings.originId == null) return@launch
            mutableState.update { it.copy(isSessionActive = true, totalRuns = configs.size) }
            sessionJob = scope.launch { coordinate(configs) }
        }
    }

    override fun startWithoutMissing() {
        scope.launch { isSkippingMissing = true }
    }

    override fun stopRuns() {
        scope.launch {
            if (!isCoordinator || !state.value.isSessionActive) return@launch
            sessionJob?.cancel()
            repeatJob?.cancel()
            val runId = state.value.runId
            if (runId != null) {
                abortRun()
                repeatStop(runId)
            }
            endSession()
        }
    }

    override fun onControlReceived(received: ReceivedControl) {
        scope.launch {
            when (received) {
                is ReceivedControl.Hello -> onHello(received)
                is ReceivedControl.Control ->
                    if (isCoordinator) onResult(received) else onControl(received)
            }
        }
    }

    // ---- Coordinator ----

    /** The app or Bluetooth restarted during a run: the other phones are still in it, so stop them. */
    private fun stopInterruptedRun() {
        val runId = settings.openRunId
        if (isCoordinator && runId != 0) repeatStop(runId)
    }

    private fun repeatStop(runId: Int) {
        stoppedRunId = runId
        repeatJob =
            scope.launch {
                repeat(Constants.STOP_REPEATS) {
                    engine.sendControl(runId, ControlMessage.Stop)
                    delay(CONTROL_REPEAT_MS)
                }
            }
    }

    private suspend fun coordinate(configs: List<RunConfig>) {
        configs.forEachIndexed { index, config ->
            if (index > 0) delay(Constants.RUN_GAP_SEC * 1_000L)
            mutableState.update { it.copy(currentRunIndex = index + 1) }
            val runId = maxOf(settings.lastRunId, phones.highestRunId) + 1
            settings.lastRunId = runId
            settings.openRunId = runId
            val members = collectRoster(runId, config)
            val start =
                ControlMessage.Start(clock.nowMs() + Constants.START_DELAY_SEC * 1_000L, config, members.mask)
            repeatStart(runId, start)
            arm(runId, start)
            runPhases(runId, start)
            settings.openRunId = 0
            collectResults(runId, start)
        }
        endSession()
    }

    /** JOIN phase: repeats JOIN until every expected phone answered or the human skips the rest. */
    private suspend fun collectRoster(
        runId: Int,
        config: RunConfig,
    ): Roster {
        val members = Roster(settings.originId ?: error("startRuns checks originId"))
        roster = members
        isSkippingMissing = false
        repeatJob?.cancel() // a STOP still being repeated; JOIN carries stoppedRunId instead
        enter(RunPhase.JOIN, runId = runId, config = config, roster = emptyList())
        syncClock()
        updateWaitingFor()
        val openedAtMs = clock.nowMs()
        while (true) {
            engine.sendControl(runId, ControlMessage.Join(members.mask, stoppedRunId))
            delay(CONTROL_REPEAT_MS)
            val openSec = (clock.nowMs() - openedAtMs) / 1_000
            val minSec = if (phones.expectedIds.isEmpty()) Constants.JOIN_WINDOW_SEC else Constants.JOIN_MIN_SEC
            val isComplete = openSec >= minSec && state.value.waitingForIds.isEmpty()
            if (isComplete || isSkippingMissing) break
        }
        mutableState.update { it.copy(waitingForIds = emptyList()) }
        return members
    }

    private fun repeatStart(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        repeatJob?.cancel()
        repeatJob =
            scope.launch {
                while (clock.nowMs() < start.startAtMs) {
                    engine.sendControl(runId, start)
                    delay(CONTROL_REPEAT_MS)
                }
            }
    }

    /** Asks for results until every roster phone's arrived or time is up, then publishes the summary. */
    private suspend fun collectResults(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        val me = settings.originId ?: return
        val own = ownResult?.takeIf { it.first == runId }?.second ?: return
        val inbox = ResultInbox(runId, start.rosterIds.filter { it != me }, pages = pagesFor(start.rosterIds))
        results = inbox
        mutableState.update { it.copy(isCollectingResults = true) }
        val deadlineMs = clock.nowMs() + Constants.RESULT_TIMEOUT_SEC * 1_000L
        while (!inbox.isComplete && clock.nowMs() < deadlineMs) {
            engine.sendControl(runId, ControlMessage.ResultRequest(inbox.missingMask(0), inbox.missingMask(1)))
            delay(Constants.RESULT_REQUEST_SEC * 1_000L)
        }
        results = null
        val summary = ResultAnalyzer.summarize(runId, start, inbox.complete() + (me to own))
        mutableState.update { it.copy(isCollectingResults = false, lastSummary = summary) }
        onSummary(summary)
    }

    private fun onResult(control: ReceivedControl.Control) {
        val message = control.message as? ControlMessage.Result ?: return
        results?.takeIf { it.runId == control.runId }?.add(control.originId, message)
    }

    private fun pagesFor(rosterIds: List<Int>): Int = if (rosterIds.max() > RunResult.ORIGINS_PER_PAGE) 2 else 1

    private fun endSession() {
        results = null
        mutableState.update {
            it.copy(
                isSessionActive = false,
                currentRunIndex = 0,
                totalRuns = 0,
                waitingForIds = emptyList(),
                isCollectingResults = false,
            )
        }
    }

    private fun updateWaitingFor() {
        if (phase != RunPhase.JOIN || !isCoordinator) return
        val members = roster ?: return
        mutableState.update { it.copy(waitingForIds = phones.expectedIds.filter { id -> id !in members }) }
    }

    private fun refreshPhones() {
        val nowMs = clock.nowMs()
        val silentIds = if (isIdle) emptyList() else roster?.members.orEmpty()
        mutableState.update {
            it.copy(
                phones = if (it.isCoordinator) phones.snapshot(nowMs, idleSinceMs, silentIds) else emptyList(),
                hasOwnNumberConflict = nowMs < ownConflictUntilMs,
            )
        }
        updateWaitingFor()
    }

    private fun onHello(hello: ReceivedControl.Hello) {
        if (hello.originId == settings.originId) {
            if (hello.info.status.installId == settings.installId) return
            ownConflictUntilMs = clock.nowMs() + Constants.PHONE_MISSING_SEC * 1_000L
            refreshPhones()
            return
        }
        if (!isCoordinator) return
        phones.onHello(hello.originId, hello.info, clock.nowMs())
        refreshPhones()
        if (phase != RunPhase.JOIN || hello.runId != state.value.runId) return
        // A phone with a used number or another app version stays in "waiting for" until it is fixed.
        val status = state.value.phones.first { it.originId == hello.originId }
        if (status.isExpected && !status.isBlocking) roster?.add(hello.originId)
        updateWaitingFor()
    }

    // ---- Participant ----

    private suspend fun announcePresence() {
        while (true) {
            if (isIdle && !isCoordinator) sendHello(runId = 0)
            val jitter = Constants.PRESENCE_JITTER_PCT / 100.0
            delay((Constants.PRESENCE_INTERVAL_SEC * 1_000 * random.nextDouble(1 - jitter, 1 + jitter)).toLong())
        }
    }

    private fun onControl(control: ReceivedControl.Control) {
        when (val message = control.message) {
            is ControlMessage.Join -> {
                trackClock(control)
                onJoin(control.runId, message)
            }
            is ControlMessage.Start -> {
                trackClock(control)
                onStart(control.runId, message)
            }
            ControlMessage.Stop -> onStop(control.runId)
            is ControlMessage.ResultRequest -> onResultRequest(control.runId, message)
            is ControlMessage.Result -> Unit // another phone's result, on its way to the coordinator
        }
    }

    /** Only for JOIN and START: RESULT packets carry the clock of another participant. */
    private fun trackClock(control: ReceivedControl.Control) {
        meshClock.onControl(control.runId, control.sentAt, control.receivedAtMs)
    }

    private fun onResultRequest(
        runId: Int,
        request: ControlMessage.ResultRequest,
    ) {
        val me = settings.originId ?: return
        val result = ownResult?.takeIf { it.first == runId }?.second ?: return
        listOf(request.missingPage0, request.missingPage1).forEachIndexed { page, mask ->
            val sentMs = lastResultSentMs[page] ?: 0
            val isRecent = clock.nowMs() - sentMs < Constants.RESULT_RESEND_SEC * 1_000L
            if (mask and (1 shl (me - 1)) == 0 || isRecent) return@forEachIndexed
            lastResultSentMs[page] = clock.nowMs()
            scope.launch {
                delay(random.nextLong(Constants.RESULT_REPLY_MAX_MS))
                engine.sendControl(runId, ControlMessage.Result(page, result.page(page)))
            }
        }
    }

    private fun onJoin(
        runId: Int,
        join: ControlMessage.Join,
    ) {
        onStop(join.stoppedRunId)
        val me = settings.originId ?: return
        if (runId == endedRunId || !(isIdle || phase == RunPhase.JOIN)) return
        lastJoinAtMs = clock.nowMs()
        if (isIdle || runId != state.value.runId) startJoining(runId)
        isHeard = join.heardMask and (1 shl (me - 1)) != 0
    }

    private fun startJoining(runId: Int) {
        enter(RunPhase.JOIN, runId = runId, config = null, roster = emptyList())
        syncClock()
        isHeard = false
        joinJob?.cancel()
        joinJob =
            scope.launch {
                while (clock.nowMs() - lastJoinAtMs < Constants.JOIN_TIMEOUT_SEC * 1_000L) {
                    if (!isHeard) sendHello(runId)
                    delay(Constants.HELLO_INTERVAL_SEC * 1_000L)
                }
                enterIdle()
            }
    }

    /** Accepted in IDLE too, for a phone that missed every JOIN. */
    private fun onStart(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        if (runId == endedRunId || !(isIdle || phase == RunPhase.JOIN)) return
        joinJob?.cancel()
        if (settings.originId !in start.rosterIds) {
            if (phase == RunPhase.JOIN) enterIdle()
            watchOtherRun(runId, start)
            return
        }
        endOtherRun()
        arm(runId, start)
        runJob = scope.launch { runPhases(runId, start) }
    }

    /** Marks a run without this phone as active until its planned end or STOP. */
    private fun watchOtherRun(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        val sendMs = start.config.messageCount * 1_000_000L / start.config.rateMilliPerSec
        val endMs = meshClock.toLocalMs(start.startAtMs) + sendMs + start.config.graceSec * 1_000L
        otherRunJob?.cancel()
        otherRunId = runId
        mutableState.update { it.copy(isOtherRunActive = true) }
        otherRunJob =
            scope.launch {
                delay(endMs - clock.nowMs())
                endOtherRun()
            }
    }

    private fun endOtherRun() {
        otherRunId = null
        mutableState.update { it.copy(isOtherRunActive = false) }
        otherRunJob?.cancel()
    }

    private fun onStop(runId: Int) {
        if (runId == 0) return
        if (runId == otherRunId) endOtherRun()
        if (runId == state.value.runId) return abortRun()
        // Not in that run: remember it, so a START still on its way does not begin it.
        endedRunId = maxOf(endedRunId ?: 0, runId)
    }

    private fun sendHello(runId: Int) {
        if (settings.originId == null) return
        engine.sendHello(
            runId,
            HelloStatus(phase, batteryPct(), settings.lastRunId, settings.installId, settings.name),
        )
    }

    // ---- Both ----

    private fun syncClock() {
        syncJob?.cancel()
        mutableState.update { it.copy(clockOffsetMs = null) }
        // Only for the log header. Offline it takes 6 s and fails; runs do not depend on it.
        syncJob =
            scope.launch {
                val offset = clockSync.measureOffsetMs()
                mutableState.update { it.copy(clockOffsetMs = offset) }
            }
    }

    private fun arm(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        val me = settings.originId ?: return
        settings.lastRunId = maxOf(settings.lastRunId, runId)
        engine.beginRun(runId, start.config)
        runLog.openRun(
            RunHeader(
                formatVersion = CsvFormat.FORMAT_VERSION,
                appVersionCode = device.appVersionCode,
                runId = runId,
                originId = me,
                isCoordinator = isCoordinator,
                model = device.model,
                androidSdk = device.androidSdk,
                clockOffsetMs = state.value.clockOffsetMs,
                capabilities = device.capabilities,
                startAtMs = start.startAtMs,
                config = start.config,
                rosterIds = start.rosterIds,
            ),
        )
        enter(RunPhase.ARMED, runId = runId, config = start.config, roster = start.rosterIds)
        if (start.config.gpsLog == 1) locationLog.start()
    }

    private suspend fun runPhases(
        runId: Int,
        start: ControlMessage.Start,
    ) {
        val config = start.config
        val lateMs = waitForStart(start.startAtMs)
        enter(RunPhase.RUNNING, detail = if (lateMs > 0) "RUNNING late=$lateMs" else null)
        for (seq in 1..config.messageCount) {
            delay(traffic.nextIntervalMs(config.rateMilliPerSec, config.rateJitterPct))
            engine.sendData(runId, seq.toLong())
        }
        enter(RunPhase.GRACE)
        delay(config.graceSec * 1_000L)
        ownResult = runId to resultSource.snapshot()
        lastResultSentMs.clear()
        enter(RunPhase.DONE)
        closeRun(runId)
    }

    /**
     * Waits for the start in short steps, because START repeats can still improve [meshClock].
     * Returns how late START arrived, or 0; a slow wake-up of the timer does not count as late.
     */
    private suspend fun waitForStart(startAtMs: Long): Long {
        fun waitMs(): Long = (if (isCoordinator) startAtMs else meshClock.toLocalMs(startAtMs)) - clock.nowMs()
        var remainingMs = waitMs()
        if (remainingMs <= 0) return -remainingMs
        while (remainingMs > 0) {
            delay(minOf(remainingMs, START_CHECK_MS))
            remainingMs = waitMs()
        }
        return 0
    }

    /** Ends JOIN or a run early because of STOP. */
    private fun abortRun() {
        val runId = state.value.runId ?: return
        joinJob?.cancel()
        runJob?.cancel()
        syncJob?.cancel()
        if (phase == RunPhase.JOIN) {
            endedRunId = runId
            enterIdle()
            return
        }
        logPhase(STOPPED)
        closeRun(runId)
    }

    private fun closeRun(runId: Int) {
        locationLog.stop()
        engine.endRun()
        runLog.closeRun()
        endedRunId = runId
        enterIdle()
    }

    private fun enterIdle() {
        idleSinceMs = clock.nowMs()
        enter(RunPhase.IDLE, runId = null, config = null, roster = emptyList())
        refreshPhones()
    }

    private fun enter(
        next: RunPhase,
        runId: Int? = state.value.runId,
        config: RunConfig? = state.value.config,
        roster: List<Int> = state.value.rosterIds,
        detail: String? = null,
    ) {
        mutableState.update { it.copy(phase = next, runId = runId, config = config, rosterIds = roster) }
        logPhase(detail ?: next.name)
    }

    private fun logPhase(detail: String) {
        eventSink.log(MeshEvent(localTsMs = clock.nowMs(), event = EventType.PHASE, detail = detail))
    }

    private companion object {
        const val CONTROL_REPEAT_MS = Constants.CONTROL_REPEAT_SEC * 1_000L
        const val PHONES_REFRESH_MS = 5_000L
        const val START_CHECK_MS = 500L
        const val STOPPED = "STOPPED"
    }
}
