package com.citymesh.poc

import android.app.Application
import android.bluetooth.BluetoothManager
import android.os.BatteryManager
import android.os.Build
import android.util.Log
import com.citymesh.poc.chat.ChatRoom
import com.citymesh.poc.contract.AppGraph
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunSummary
import com.citymesh.poc.engine.MeshEngine
import com.citymesh.poc.metrics.CompositeEventSink
import com.citymesh.poc.metrics.EventLogger
import com.citymesh.poc.metrics.LiveStats
import com.citymesh.poc.metrics.ResultCollector
import com.citymesh.poc.metrics.ResultFormat
import com.citymesh.poc.radio.BleRadio
import com.citymesh.poc.run.ClockSync
import com.citymesh.poc.run.DeviceInfo
import com.citymesh.poc.run.RunController
import com.citymesh.poc.run.SntpClient
import com.citymesh.poc.service.LocationLogger
import com.citymesh.poc.service.PrefsDeviceSettings
import com.citymesh.poc.service.SteadyClock
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Application class and the only place objects are built (manual DI, ARCHITECTURE §3).
 * [MeshService][com.citymesh.poc.service.MeshService] calls [startMesh] / [stopMesh]; the UI
 * observes [graphFlow].
 */
class MeshApp : Application() {
    private val mutableGraph = MutableStateFlow<AppGraph?>(null)

    /** The object graph while the mesh runs, else null. */
    val graphFlow: StateFlow<AppGraph?> = mutableGraph.asStateFlow()

    /** The object graph, or null when the mesh is not running. */
    val graph: AppGraph? get() = mutableGraph.value

    /** Phone settings; available from start-up so Setup can set the originId first. */
    val settings: PrefsDeviceSettings by lazy { PrefsDeviceSettings(this) }

    /** Folder of the CSV logs (SPEC §8). */
    val runsDirectory: File get() = File(getExternalFilesDir(null), "runs")

    // One for the whole app, so times stay comparable when Bluetooth restarts the mesh.
    private val clock: Clock = SteadyClock()

    /** The chat room; lives as long as the app, so messages survive a Bluetooth restart. */
    val chatRoom = ChatRoom(myId = { settings.originId })

    /** Set by the service: false if Android started it without access to location (SPEC §7.7). */
    @Volatile
    var canServiceUseLocation: Boolean = false

    private var scopes: List<CoroutineScope> = emptyList()
    private var locationLog: LocationLogger? = null

    // App-lifetime, never cancelled: the CSV writer must be able to drain after stopMesh().
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var engine: MeshEngine? = null

    /** Builds and starts the whole graph. Does nothing if already running. */
    fun startMesh() {
        if (engine != null) return
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        // Both are null while Bluetooth is switching off, even if the caller just saw it on.
        if (adapter?.bluetoothLeAdvertiser == null || adapter.bluetoothLeScanner == null) {
            Log.w(TAG, "Bluetooth is not available; mesh not started")
            return
        }
        val engineScope = singleThreadScope()
        val runScope = singleThreadScope()
        val liveStats = LiveStats()
        val logger = EventLogger(runsDirectory, ioScope) { e -> Log.e(TAG, "CSV write failed", e) }
        val collector = ResultCollector(runScope)
        val sink = CompositeEventSink(logger, liveStats, collector, chatRoom)
        val radio = BleRadio(adapter, clock, sink)
        val meshEngine =
            MeshEngine(
                radio = radio,
                clock = clock,
                random = Random.Default,
                eventSink = sink,
                myId = { settings.originId ?: 0 },
                appVersionCode = BuildConfig.VERSION_CODE,
                scope = engineScope,
            )
        val location = LocationLogger(this, clock, sink) { canServiceUseLocation }
        val sntp = SntpClient(clock)
        val controller =
            RunController(
                engine = meshEngine,
                runLog = logger,
                eventSink = sink,
                settings = settings,
                clock = clock,
                random = Random.Default,
                device =
                    DeviceInfo(
                        model = "${Build.MANUFACTURER} ${Build.MODEL}",
                        androidSdk = Build.VERSION.SDK_INT,
                        appVersionCode = BuildConfig.VERSION_CODE,
                        capabilities = radio.capabilities,
                    ),
                clockSync = ClockSync { withContext(Dispatchers.IO) { sntp.query() } },
                batteryPct = ::batteryPct,
                resultSource = collector,
                locationLog = location,
                onSummary = ::saveSummary,
                scope = runScope,
            )
        meshEngine.setControlListener { received ->
            controller.onControlReceived(received)
            chatRoom.onControl(received, clock.nowMs())
        }
        meshEngine.setChatListener(chatRoom::onChat)
        meshEngine.start()
        scopes = listOf(runScope, engineScope)
        engine = meshEngine
        locationLog = location
        mutableGraph.value =
            AppGraph(
                settings = settings,
                clock = clock,
                capabilities = radio.capabilities,
                eventSink = sink,
                runLog = logger,
                engine = meshEngine,
                runController = controller,
                liveStats = liveStats,
            )
    }

    /**
     * Stops the run controller first (no new sends), then engine and radio, then closes the log.
     * The logger's IO scope lives on, so rows already queued are still written.
     */
    fun stopMesh() {
        val graph = mutableGraph.value
        scopes.firstOrNull()?.cancel() // runScope
        locationLog?.close()
        locationLog = null
        engine?.stop()
        graph?.runLog?.closeRun()
        // The chat room outlives the mesh, so tell it that a run cut off here is over.
        chatRoom.log(MeshEvent(clock.nowMs(), EventType.PHASE, detail = RunPhase.IDLE.name))
        mutableGraph.value = null
        scopes.drop(1).forEach { it.cancel() }
        scopes = emptyList()
        engine = null
    }

    /** Written under another name first, so a computer never reads half a file. */
    private fun saveSummary(summary: RunSummary) {
        ioScope.launch {
            try {
                val directory = File(getExternalFilesDir(null), "results").apply { mkdirs() }
                val part = File(directory, "part.tmp").apply { writeText(ResultFormat.text(summary)) }
                val file = File(directory, ResultFormat.fileName(summary.runId))
                if (!part.renameTo(file)) throw IOException("rename failed")
            } catch (e: IOException) {
                Log.e(TAG, "Result write failed", e)
            }
        }
    }

    private fun batteryPct(): Int? =
        getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 }

    private fun singleThreadScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

    private companion object {
        const val TAG = "MeshCity/MeshApp"
    }
}
