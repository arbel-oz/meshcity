package com.citymesh.poc.run

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.HelloInfo
import com.citymesh.poc.contract.LocationLog
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.OriginResult
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunResult
import com.citymesh.poc.contract.RunSummary
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Run controllers of several phones joined by a lossy, slow network, with wrong clocks and no
 * internet. Carries HELLO and CONTROL only.
 */
class FakeMesh(
    private val scope: CoroutineScope,
    private val trueTimeMs: () -> Long,
    private val lossPct: Int,
    private val maxDelayMs: Long = 400,
    seed: Int = 7,
) {
    /** One simulated phone. */
    class Phone(
        val settings: MemorySettings,
        val engine: FakeEngine,
        val runLog: FakeRunLog,
        val controller: RunController,
        val clock: Clock,
        val phases: MutableList<Pair<String, Long>>,
    ) {
        var isOnline = true
        val summaries = mutableListOf<RunSummary>()
        val locationCalls = mutableListOf<String>()
    }

    private val random = Random(seed)
    val phones = mutableListOf<Phone>()

    /** Adds a phone whose clock is wrong by [clockErrorMs]. */
    fun add(
        originId: Int,
        clockErrorMs: Long = 0,
        isCoordinator: Boolean = false,
        lastRunId: Int = 0,
        installId: Long = originId.toLong(),
        settings: MemorySettings = MemorySettings(originId, lastRunId, isCoordinator, installId),
        scope: CoroutineScope = this.scope,
        appVersionCode: Int = 1,
    ): Phone {
        val clock = Clock { trueTimeMs() + clockErrorMs }
        val runLog = FakeRunLog()
        val phases = mutableListOf<Pair<String, Long>>()
        lateinit var phone: Phone
        val engine =
            FakeEngine(
                onHello = { runId, status ->
                    val info = HelloInfo(CAPABILITIES, 4, appVersionCode, status)
                    deliver(phone) { ReceivedControl.Hello(runId, originId, info) }
                },
                onControl = { runId, message ->
                    val sentAt = clock.nowMs()
                    deliver(phone) { to -> ReceivedControl.Control(runId, originId, message, sentAt, to.clock.nowMs()) }
                },
            )
        val controller =
            RunController(
                engine = engine,
                runLog = runLog,
                eventSink = EventSink { e: MeshEvent -> phases += e.detail.orEmpty() to trueTimeMs() },
                settings = settings,
                clock = clock,
                random = Random(originId),
                device = DeviceInfo("test", 34, 1, CAPABILITIES),
                clockSync = ClockSync { null },
                batteryPct = { 80 },
                resultSource = { RunResult(3, originId, 0, 0, 0, 0, 0, List(15) { OriginResult(received = 3) }) },
                locationLog =
                    object : LocationLog {
                        override fun start() {
                            phone.locationCalls += "start"
                        }

                        override fun stop() {
                            phone.locationCalls += "stop"
                        }
                    },
                onSummary = { phone.summaries += it },
                scope = scope,
            )
        phone = Phone(settings, engine, runLog, controller, clock, phases)
        phones += phone
        return phone
    }

    private fun deliver(
        from: Phone,
        packet: (to: Phone) -> ReceivedControl,
    ) {
        if (!from.isOnline) return
        phones.filter { it !== from }.forEach { to ->
            if (random.nextInt(100) < lossPct) return@forEach
            val delayMs = random.nextLong(20, maxDelayMs)
            scope.launch {
                delay(delayMs)
                if (to.isOnline) to.controller.onControlReceived(packet(to))
            }
        }
    }

    private companion object {
        val CAPABILITIES = Capabilities(true, true, true, 1650)
    }
}
