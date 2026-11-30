package com.citymesh.poc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R
import com.citymesh.poc.contract.LiveCounters
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.contract.RunState
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower

/** Run: switches, coordinator form, live counters, Export (ARCHITECTURE §7). Stateless. */
@Composable
fun RunScreen(
    myId: Int,
    run: RunState,
    counters: LiveCounters,
    expectedReceived: Int,
    form: ConfigForm,
    onFormChange: (ConfigForm) -> Unit,
    onReadyChange: (Boolean) -> Unit,
    onCoordinatorChange: (Boolean) -> Unit,
    onNewRun: () -> Unit,
    onExport: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val idle = run.phase == RunPhase.IDLE || run.phase == RunPhase.DONE
    val unknown = stringResource(R.string.unknown)
    val dash = stringResource(R.string.none_dash)
    Column(
        modifier = modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.run_title, myId, run.phase.name), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(
                R.string.run_id,
                run.runId?.toString() ?: dash,
                run.rosterIds.joinToString(",").ifEmpty { dash },
                run.clockOffsetMs?.let { stringResource(R.string.offset_ms, it) } ?: unknown,
            ),
        )
        LabeledSwitch(stringResource(R.string.run_ready), run.isReady, onReadyChange, enabled = !run.isCoordinator)
        LabeledSwitch(stringResource(R.string.run_coordinator), run.isCoordinator, onCoordinatorChange, enabled = idle)
        if (run.isCoordinator) ConfigSection(form, onFormChange, onNewRun, enabled = idle)
        Text(stringResource(R.string.run_counters_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.run_sent, counters.sent))
        Text(stringResource(R.string.run_received, counters.uniqueReceived, expectedReceived))
        Text(stringResource(R.string.run_duplicates, counters.duplicates))
        Text(stringResource(R.string.run_relayed, counters.relayed, counters.suppressed))
        Text(stringResource(R.string.run_errors, counters.corrupt, counters.advErrors))
        Text(stringResource(R.string.run_queue, counters.queueDepth))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onExport) { Text(stringResource(R.string.run_export)) }
            OutlinedButton(onClick = onStop, enabled = idle) { Text(stringResource(R.string.run_stop)) }
        }
    }
}

@Composable
private fun ConfigSection(
    form: ConfigForm,
    onFormChange: (ConfigForm) -> Unit,
    onNewRun: () -> Unit,
    enabled: Boolean,
) {
    Text(stringResource(R.string.run_config_title), style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SecondaryPhy.entries.forEach { phy ->
            FilterChip(
                selected = form.secondaryPhy == phy,
                onClick = { onFormChange(form.copy(secondaryPhy = phy)) },
                label = { Text(phy.label) },
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TxPower.entries.forEach { power ->
            FilterChip(
                selected = form.txPower == power,
                onClick = { onFormChange(form.copy(txPower = power)) },
                label = { Text(power.name) },
            )
        }
    }
    val invalid = form.invalidFields()
    ConfigForm.RANGES.keys.forEach { key ->
        OutlinedTextField(
            value = form.fields[key].orEmpty(),
            onValueChange = { onFormChange(form.with(key, it)) },
            label = { Text(key) },
            isError = key in invalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (invalid.isNotEmpty()) {
        Text(
            stringResource(R.string.run_config_invalid, invalid.joinToString()),
            color = MaterialTheme.colorScheme.error,
        )
    }
    Button(onClick = onNewRun, enabled = enabled && invalid.isEmpty(), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.run_new))
    }
}

@Composable
private fun LabeledSwitch(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
        Text(label)
    }
}
