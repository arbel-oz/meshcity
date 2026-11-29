package com.citymesh.poc

import android.app.Application
import android.bluetooth.BluetoothManager
import android.util.Log
import com.citymesh.poc.contract.AppGraph
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.engine.MeshEngine
import com.citymesh.poc.radio.BleRadio
import com.citymesh.poc.service.PrefsDeviceSettings
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Application class and the only place objects are built (manual DI, ARCHITECTURE §3).
 * [MeshService] calls [startMesh] / [stopMesh]. The full [AppGraph] (run controller, logger, live
 * stats from gemini's G1/G2) is wired in task C5b; until then [graph] stays null.
 */
class MeshApp : Application() {
    /** The object graph, or null before it is built. */
    var graph: AppGraph? = null
        private set

    /** Phone settings; available from start-up so Setup can set the originId first. */
    val settings: PrefsDeviceSettings by lazy { PrefsDeviceSettings(this) }

    private var scope: CoroutineScope? = null
    private var engine: MeshEngine? = null

    /** Builds radio and engine and starts them. Does nothing if already running. */
    fun startMesh() {
        if (engine != null) return
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null) {
            Log.w("MeshCity/MeshApp", "No Bluetooth adapter; mesh not started")
            return
        }
        val meshScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
        val clock = Clock.SYSTEM
        val sink = EventSink { } // Replaced by gemini's CompositeEventSink in C5b.
        val radio = BleRadio(adapter, clock, sink)
        val meshEngine =
            MeshEngine(
                radio = radio,
                clock = clock,
                random = Random.Default,
                eventSink = sink,
                myId = { settings.originId ?: 0 },
                appVersionCode = BuildConfig.VERSION_CODE,
                scope = meshScope,
            )
        meshEngine.start()
        scope = meshScope
        engine = meshEngine
    }

    /** Stops the engine and radio and cancels their coroutines. */
    fun stopMesh() {
        engine?.stop()
        scope?.cancel()
        engine = null
        scope = null
    }
}
