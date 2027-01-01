package com.citymesh.poc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R
import com.citymesh.poc.contract.PhoneStatus
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunState
import com.citymesh.poc.contract.RunSummary
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower

/** Progress of the running queue, phones it waits for, and Stop. */
@Composable
internal fun SessionSection(
    run: RunState,
    onStartWithoutMissing: () -> Unit,
    onStopRuns: () -> Unit,
) {
    val parameters = run.config?.let { describe(it) }.orEmpty()
    Text(
        stringResource(R.string.session_progress, run.currentRunIndex, run.totalRuns, parameters),
        style = MaterialTheme.typography.titleMedium,
    )
    if (run.isCollectingResults) Text(stringResource(R.string.session_collecting))
    if (run.waitingForIds.isNotEmpty()) {
        Text(
            stringResource(R.string.session_waiting_for, run.waitingForIds.joinToString()),
            color = MaterialTheme.colorScheme.error,
        )
        OutlinedButton(onClick = onStartWithoutMissing) { Text(stringResource(R.string.session_skip)) }
    }
    Button(onClick = onStopRuns, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.session_stop)) }
}

/** Combined result of the last finished run. */
@Composable
internal fun SummarySection(summary: RunSummary) {
    val unknown = stringResource(R.string.unknown)
    Text(stringResource(R.string.summary_title, summary.runId), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(
            R.string.summary_line,
            summary.deliveryPct?.let { stringResource(R.string.summary_percent, it) } ?: unknown,
            summary.worstP95Ms?.let { stringResource(R.string.offset_ms, it) } ?: unknown,
        ),
    )
    if (summary.missingResultIds.isNotEmpty()) {
        Text(
            stringResource(R.string.summary_missing, summary.missingResultIds.joinToString()),
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (summary.config.resendMax > 0) {
        Text(stringResource(R.string.summary_resent, summary.phoneResults.values.sumOf { it.resent }))
    }
    DistanceLines(summary)
}

/** Distance of every two phones whose positions are known; the error is the sum of both radii. */
@Composable
private fun DistanceLines(summary: RunSummary) {
    summary.pairs.filter { it.originId < it.receiverId }.forEach { pair ->
        val distanceM = pair.distanceM ?: return@forEach
        val errorM =
            listOf(pair.originId, pair.receiverId).sumOf { summary.phoneResults[it]?.position?.accuracyM ?: 0 }
        Text(stringResource(R.string.summary_distance, pair.originId, pair.receiverId, distanceM, errorM))
    }
}

/** Every phone heard, with a checkbox to take part in the runs. */
@Composable
internal fun PhonesSection(
    phones: List<PhoneStatus>,
    onExpectedChange: (originId: Int, expected: Boolean) -> Unit,
    enabled: Boolean,
) {
    Text(
        stringResource(R.string.phones_title, phones.count { !it.isMissing }, phones.count { it.isExpected }),
        style = MaterialTheme.typography.titleMedium,
    )
    if (phones.isEmpty()) Text(stringResource(R.string.phones_none))
    phones.forEach { phone ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = phone.isExpected,
                onCheckedChange = { onExpectedChange(phone.originId, it) },
                enabled = enabled,
            )
            val battery =
                phone.batteryPct?.let { stringResource(R.string.percent, it) } ?: stringResource(R.string.unknown)
            Text(stringResource(R.string.phones_line, phone.originId, phone.name, battery), Modifier.weight(1f))
            problemOf(phone)?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        }
    }
}

/** The queue, the parameter form that adds to it, and Start. */
@Composable
internal fun QueueSection(
    run: RunState,
    form: ConfigForm,
    onFormChange: (ConfigForm) -> Unit,
    queue: List<QueuedRun>,
    onQueueChange: (List<QueuedRun>) -> Unit,
    onStartRuns: () -> Unit,
) {
    var repeatsText by rememberSaveable { mutableStateOf("1") }
    val repeats = repeatsText.trim().toIntOrNull()?.takeIf { it in RunQueue.REPEATS }
    val config = form.toConfigOrNull()
    Text(
        stringResource(R.string.queue_title, queue.sumOf { it.repeats }),
        style = MaterialTheme.typography.titleMedium,
    )
    queue.forEachIndexed { index, entry ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.queue_entry, entry.repeats, describe(entry.config)), Modifier.weight(1f))
            TextButton(onClick = { onQueueChange(queue.filterIndexed { i, _ -> i != index }) }) {
                Text(stringResource(R.string.queue_remove))
            }
        }
    }
    val canStart = queue.isNotEmpty() && !run.hasOwnNumberConflict && run.phones.none { it.isBlocking }
    Button(onClick = onStartRuns, enabled = canStart, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.queue_start))
    }
    ConfigFields(form, onFormChange)
    OutlinedTextField(
        value = repeatsText,
        onValueChange = { repeatsText = it },
        label = { Text(stringResource(R.string.queue_repeats)) },
        isError = repeats == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(
        onClick = { if (config != null && repeats != null) onQueueChange(queue + QueuedRun(config, repeats)) },
        enabled = config != null && repeats != null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.queue_add))
    }
}

@Composable
private fun ConfigFields(
    form: ConfigForm,
    onFormChange: (ConfigForm) -> Unit,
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
}

@Composable
private fun describe(config: RunConfig): String =
    RunQueue.describe(config).ifEmpty { stringResource(R.string.queue_defaults) }

private fun problemOf(phone: PhoneStatus): Int? =
    when {
        phone.hasNumberConflict -> R.string.phones_conflict
        phone.hasOtherVersion -> R.string.phones_version
        phone.isMissing -> R.string.phones_missing
        else -> null
    }
