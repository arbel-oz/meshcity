package com.citymesh.poc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R
import com.citymesh.poc.contract.LiveCounters
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunState

/** Run: status, coordinator section, live counters, Export (ARCHITECTURE §7). Stateless. */
@Composable
fun RunScreen(
    myId: Int,
    myName: String,
    run: RunState,
    counters: LiveCounters,
    expectedReceived: Int,
    form: ConfigForm,
    onFormChange: (ConfigForm) -> Unit,
    queue: List<QueuedRun>,
    onQueueChange: (List<QueuedRun>) -> Unit,
    onCoordinatorChange: (Boolean) -> Unit,
    onExpectedChange: (originId: Int, expected: Boolean) -> Unit,
    onStartRuns: () -> Unit,
    onStartWithoutMissing: () -> Unit,
    onStopRuns: () -> Unit,
    location: LocationState,
    onAllowLocation: () -> Unit,
    onExport: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val idle = (run.phase == RunPhase.IDLE || run.phase == RunPhase.DONE) && !run.isSessionActive
    val unknown = stringResource(R.string.unknown)
    val dash = stringResource(R.string.none_dash)
    Column(
        modifier = modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.run_title, myName, myId, run.phase.name),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            stringResource(
                R.string.run_id,
                run.runId?.toString() ?: dash,
                run.rosterIds.joinToString(",").ifEmpty { dash },
                run.clockOffsetMs?.let { stringResource(R.string.offset_ms, it) } ?: unknown,
            ),
        )
        if (run.hasOwnNumberConflict) {
            Text(stringResource(R.string.run_own_conflict), color = MaterialTheme.colorScheme.error)
        }
        if (!run.isCoordinator && idle) Text(stringResource(R.string.run_waiting))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = run.isCoordinator, onCheckedChange = onCoordinatorChange, enabled = idle)
            Text(stringResource(R.string.run_coordinator))
        }
        if (run.isCoordinator) {
            if (run.isSessionActive) SessionSection(run, onStartWithoutMissing, onStopRuns)
            run.lastSummary?.let { SummarySection(it) }
            PhonesSection(run.phones, onExpectedChange, enabled = idle)
            if (idle) QueueSection(run, form, onFormChange, queue, onQueueChange, onStartRuns)
        }
        CountersSection(counters, expectedReceived)
        LocationSection(location, onAllowLocation)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onExport) { Text(stringResource(R.string.run_export)) }
            OutlinedButton(onClick = onStop, enabled = idle) { Text(stringResource(R.string.run_stop)) }
        }
    }
}

@Composable
private fun CountersSection(
    counters: LiveCounters,
    expectedReceived: Int,
) {
    Text(stringResource(R.string.run_counters_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.run_sent, counters.sent))
    Text(stringResource(R.string.run_received, counters.uniqueReceived, expectedReceived))
    Text(stringResource(R.string.run_duplicates, counters.duplicates))
    Text(stringResource(R.string.run_relayed, counters.relayed, counters.suppressed))
    Text(stringResource(R.string.run_errors, counters.corrupt, counters.advErrors))
    Text(stringResource(R.string.run_queue, counters.queueDepth))
}
