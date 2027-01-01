package com.citymesh.poc.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import com.citymesh.poc.contract.ChatContent
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunState
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower
import com.citymesh.poc.packet.ChatPayload
import com.citymesh.poc.packet.HelloPayload
import com.citymesh.poc.radio.CapabilityProbe
import com.citymesh.poc.service.BluetoothPreconditions
import com.citymesh.poc.service.MeshService
import kotlinx.coroutines.delay

/** The only activity: Setup until the mesh runs, then the chat room and the lab (ARCHITECTURE §7). */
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

    private var wasLocationRefused = false

    private val locationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
            // Refused again and Android shows no dialog any more, so open the app's settings.
            val isRefused = answers[Manifest.permission.ACCESS_FINE_LOCATION] == false
            val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)
            if (isRefused && !canAskAgain && wasLocationRefused) openAppSettings()
            if (isRefused) wasLocationRefused = true
            refreshTick++
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MeshTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val graph by app.graphFlow.collectAsStateWithLifecycle()
                    // Kept here, not in Run: the graph is null while Bluetooth is off.
                    val form = rememberSaveable(stateSaver = FORM_SAVER) { mutableStateOf(ConfigForm()) }
                    val queue = rememberSaveable(stateSaver = QUEUE_SAVER) { mutableStateOf(emptyList<QueuedRun>()) }
                    val draft = rememberSaveable { mutableStateOf("") }
                    val running = graph
                    if (running == null) Setup() else Home(running, form, queue, draft)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Also while it runs: the service may use location only if started with the app on screen.
        val needsLocation = BluetoothPreconditions.hasLocationPermission(this) && !app.canServiceUseLocation
        if (app.settings.canAutoStart && (app.graph == null || needsLocation)) {
            MeshService.start(this, isAppVisible = true)
        }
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
        var nameText by rememberSaveable { mutableStateOf(app.settings.name) }
        val tick = refreshTick
        val state =
            remember(tick, nameText, originIdText) {
                SetupState(
                    nameText = nameText,
                    originIdText = originIdText,
                    capabilities = CapabilityProbe.probe(getSystemService(BluetoothManager::class.java)?.adapter),
                    missingPermissions = BluetoothPreconditions.missingPermissions(this),
                    isBluetoothOn = BluetoothPreconditions.isBluetoothOn(this),
                    isLocationOk = BluetoothPreconditions.isLocationOkForScan(this),
                    isBatteryUnrestricted = BluetoothPreconditions.isBatteryUnrestricted(this),
                    location = locationState(),
                )
            }
        SetupScreen(
            state = state,
            modifier = Modifier.safeDrawingPadding(),
            onNameChange = { nameText = HelloPayload.trimName(it) },
            onOriginIdChange = { originIdText = it },
            onGrantPermissions = {
                permissionsBeforeRequest = BluetoothPreconditions.missingPermissions(this)
                permissionLauncher.launch(permissionsBeforeRequest.toTypedArray())
            },
            onAllowBackground = ::requestBatteryExemption,
            onAllowLocation = ::requestLocation,
            onStart = {
                app.settings.originId = state.originId
                app.settings.name = state.name
                app.settings.isMeshWanted = true
                if (!MeshService.start(this, isAppVisible = true)) refreshTick++
            },
        )
    }

    @Composable
    private fun Home(
        graph: AppGraph,
        form: MutableState<ConfigForm>,
        queue: MutableState<List<QueuedRun>>,
        draftState: MutableState<String>,
    ) {
        val chat by app.chatRoom.state.collectAsStateWithLifecycle()
        val run by graph.runController.state.collectAsStateWithLifecycle()
        var tab by rememberSaveable { mutableStateOf(HomeTab.CHAT) }
        var filter by rememberSaveable { mutableStateOf(ChatFilter.ALL) }
        var draft by draftState
        // Kept here, not in Run: the lab is not on screen while the chat is.
        var lastExpected by rememberSaveable { mutableIntStateOf(0) }
        LaunchedEffect(run.config, run.rosterIds) { expectedReceived(run)?.let { lastExpected = it } }
        var nowMs by remember { mutableLongStateOf(graph.clock.nowMs()) }
        LaunchedEffect(graph) {
            while (true) {
                nowMs = graph.clock.nowMs()
                delay(NEARBY_REFRESH_MS)
            }
        }
        var lastSeenId by rememberSaveable { mutableLongStateOf(0) }
        LaunchedEffect(tab, chat.nextLineId) {
            // After the process was killed the ids start at 1 again, below the restored value.
            val isRestarted = lastSeenId >= chat.nextLineId
            if (tab == HomeTab.CHAT || isRestarted) lastSeenId = chat.nextLineId - 1
        }
        val unread = if (tab == HomeTab.CHAT) 0 else chat.unreadAfter(lastSeenId)
        val nearby = chat.phonesNearby(nowMs)
        KeepScreenOn()
        HomeScreen(app.settings.name, nearby, unread, tab, onTabChange = { tab = it }) { shown ->
            when (shown) {
                HomeTab.LAB -> Run(graph, run, lastExpected, form, queue)
                HomeTab.CHAT ->
                    ChatScreen(
                        chat = chat,
                        myName = app.settings.name,
                        filter = filter,
                        onFilterChange = { filter = it },
                        draft = draft,
                        onDraftChange = { draft = ChatPayload.trimText(it) },
                        canSend = run.phase.isQuiet() && !run.isSessionActive && !run.isOtherRunActive,
                        isAlone = nearby.isEmpty(),
                        onSend = {
                            graph.engine.sendChat(ChatContent(app.settings.name, draft))
                            draft = ""
                            if (filter == ChatFilter.TESTS) filter = ChatFilter.ALL
                        },
                    )
            }
        }
    }

    private fun RunPhase.isQuiet() = this == RunPhase.IDLE || this == RunPhase.DONE

    @Composable
    private fun Run(
        graph: AppGraph,
        run: RunState,
        lastExpected: Int,
        formState: MutableState<ConfigForm>,
        queueState: MutableState<List<QueuedRun>>,
    ) {
        val counters by graph.liveStats.counters.collectAsStateWithLifecycle()
        var form by formState
        var queue by queueState
        RunScreen(
            myId = app.settings.originId ?: 0,
            myName = app.settings.name,
            run = run,
            counters = counters,
            expectedReceived = lastExpected,
            form = form,
            onFormChange = { form = it },
            onCoordinatorChange = graph.runController::setCoordinator,
            queue = queue,
            onQueueChange = { queue = it },
            onExpectedChange = graph.runController::setExpected,
            onStartRuns = { graph.runController.startRuns(RunQueue.expand(queue)) },
            onStartWithoutMissing = graph.runController::startWithoutMissing,
            onStopRuns = graph.runController::stopRuns,
            location = remember(refreshTick) { locationState() },
            onAllowLocation = ::requestLocation,
            onExport = ::exportLogs,
            onStop = {
                app.settings.isMeshWanted = false
                MeshService.stop(this)
            },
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

    @SuppressLint("BatteryLife") // Test phones must keep relaying while nobody touches them.
    private fun requestBatteryExemption() {
        val uri = Uri.fromParts("package", packageName, null)
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, uri))
    }

    private fun requestLocation() {
        locationLauncher.launch(BluetoothPreconditions.LOCATION_PERMISSIONS.toTypedArray())
    }

    private fun locationState(): LocationState =
        when {
            !BluetoothPreconditions.hasLocationPermission(this) -> LocationState.NO_PERMISSION
            !BluetoothPreconditions.isLocationOn(this) -> LocationState.OFF
            else -> LocationState.READY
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
        const val NEARBY_REFRESH_MS = 2_000L

        // Keeps the coordinator's edits across rotation.
        val FORM_SAVER: Saver<ConfigForm, Any> =
            Saver(
                save = { f -> formToList(f) },
                restore = { saved -> formFromList(saved as List<*>) },
            )

        val QUEUE_SAVER: Saver<List<QueuedRun>, Any> =
            Saver(
                save = { queue ->
                    ArrayList(queue.map { arrayListOf(formToList(ConfigForm.of(it.config)), it.repeats) })
                },
                restore = { saved ->
                    (saved as List<*>).mapNotNull { entry ->
                        val (form, repeats) = entry as List<*>
                        formFromList(form as List<*>).toConfigOrNull()?.let { QueuedRun(it, repeats as Int) }
                    }
                },
            )

        fun formToList(form: ConfigForm): ArrayList<Any> =
            arrayListOf(HashMap(form.fields), form.secondaryPhy.name, form.txPower.name)

        @Suppress("UNCHECKED_CAST")
        fun formFromList(list: List<*>): ConfigForm =
            ConfigForm(
                // The defaults first: the saved form may be from a version with fewer parameters.
                fields = ConfigForm().fields + (list[0] as Map<String, String>),
                secondaryPhy = SecondaryPhy.valueOf(list[1] as String),
                txPower = TxPower.valueOf(list[2] as String),
            )
    }
}
