package com.citymesh.poc.ui

import android.bluetooth.BluetoothManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.citymesh.poc.MeshApp
import com.citymesh.poc.R
import com.citymesh.poc.contract.AppGraph
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower
import com.citymesh.poc.radio.CapabilityProbe
import com.citymesh.poc.service.BluetoothPreconditions
import com.citymesh.poc.service.MeshService

/** The only activity: Setup until the mesh runs, then Run (ARCHITECTURE §7). */
class MainActivity : ComponentActivity() {
    private val app: MeshApp get() = application as MeshApp
    private var refreshTick by mutableIntStateOf(0)

    private var permissionsBeforeRequest: List<String> = emptyList()

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            // Permanently denied: Android shows no dialog any more, so open the app's settings.
            if (BluetoothPreconditions.missingPermissions(this) == permissionsBeforeRequest) openAppSettings()
            refreshTick++
        }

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
        var originIdText by rememberSaveable {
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
                permissionsBeforeRequest = BluetoothPreconditions.missingPermissions(this)
                permissionLauncher.launch(permissionsBeforeRequest.toTypedArray())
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
        var form by rememberSaveable(stateSaver = FORM_SAVER) { mutableStateOf(ConfigForm()) }
        var lastExpected by rememberSaveable { mutableIntStateOf(0) }
        LaunchedEffect(run.config, run.rosterIds) { expectedReceived(run)?.let { lastExpected = it } }
        KeepScreenOn()
        RunScreen(
            myId = app.settings.originId ?: 0,
            run = run,
            counters = counters,
            expectedReceived = lastExpected,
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

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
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

    private companion object {
        // Keeps the coordinator's edits across rotation.
        val FORM_SAVER: Saver<ConfigForm, Any> =
            Saver(
                save = { f -> arrayListOf(HashMap(f.fields), f.secondaryPhy.name, f.txPower.name) },
                restore = { saved ->
                    val list = saved as List<*>
                    @Suppress("UNCHECKED_CAST")
                    ConfigForm(
                        fields = list[0] as Map<String, String>,
                        secondaryPhy = SecondaryPhy.valueOf(list[1] as String),
                        txPower = TxPower.valueOf(list[2] as String),
                    )
                },
            )
    }
}
