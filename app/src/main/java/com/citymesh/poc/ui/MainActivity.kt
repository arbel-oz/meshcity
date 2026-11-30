package com.citymesh.poc.ui

import android.bluetooth.BluetoothManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.citymesh.poc.MeshApp
import com.citymesh.poc.R
import com.citymesh.poc.contract.AppGraph
import com.citymesh.poc.radio.CapabilityProbe
import com.citymesh.poc.service.BluetoothPreconditions
import com.citymesh.poc.service.MeshService

/** The only activity: Setup until the mesh runs, then Run (ARCHITECTURE §7). */
class MainActivity : ComponentActivity() {
    private val app: MeshApp get() = application as MeshApp
    private var refreshTick by mutableIntStateOf(0)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refreshTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val graph by app.graphFlow.collectAsStateWithLifecycle()
                    val running = graph
                    if (running == null) Setup() else Run(running)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTick++ // Bluetooth or permissions may have changed in system settings.
    }

    @Composable
    private fun Setup() {
        var originIdText by remember {
            mutableStateOf(
                app.settings.originId
                    ?.toString()
                    .orEmpty(),
            )
        }
        val tick = refreshTick
        val state =
            remember(tick, originIdText) {
                SetupState(
                    originIdText = originIdText,
                    capabilities = CapabilityProbe.probe(getSystemService(BluetoothManager::class.java)?.adapter),
                    missingPermissions = BluetoothPreconditions.missingPermissions(this),
                    isBluetoothOn = BluetoothPreconditions.isBluetoothOn(this),
                    isLocationOk = BluetoothPreconditions.isLocationOkForScan(this),
                )
            }
        SetupScreen(
            state = state,
            onOriginIdChange = { originIdText = it },
            onGrantPermissions = {
                permissionLauncher.launch(BluetoothPreconditions.missingPermissions(this).toTypedArray())
            },
            onStart = {
                app.settings.originId = state.originId
                if (!MeshService.start(this)) refreshTick++
            },
        )
    }

    @Composable
    private fun Run(graph: AppGraph) {
        val run by graph.runController.state.collectAsStateWithLifecycle()
        val counters by graph.liveStats.counters.collectAsStateWithLifecycle()
        var form by remember { mutableStateOf(ConfigForm()) }
        KeepScreenOn()
        RunScreen(
            myId = app.settings.originId ?: 0,
            run = run,
            counters = counters,
            form = form,
            onFormChange = { form = it },
            onReadyChange = graph.runController::setReady,
            onCoordinatorChange = graph.runController::setCoordinator,
            onNewRun = { form.toConfigOrNull()?.let(graph.runController::newRun) },
            onExport = ::exportLogs,
            onStop = { MeshService.stop(this) },
        )
    }

    @Composable
    private fun KeepScreenOn() {
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
    }

    private fun exportLogs() {
        val files =
            app.runsDirectory
                .listFiles { f -> f.name.endsWith(".csv") }
                .orEmpty()
                .sortedBy { it.name }
        if (files.isEmpty()) {
            Toast.makeText(this, R.string.run_export_none, Toast.LENGTH_SHORT).show()
            return
        }
        val uris = files.map { FileProvider.getUriForFile(this, "$packageName.logs", it) }
        val share =
            Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("text/csv")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(share, getString(R.string.run_export)))
    }
}
