package com.citymesh.poc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R

/** Setup: originId, capability results, permissions, Bluetooth (ARCHITECTURE §7). Stateless. */
@Composable
fun SetupScreen(
    state: SetupState,
    onNameChange: (String) -> Unit,
    onOriginIdChange: (String) -> Unit,
    onGrantPermissions: () -> Unit,
    onAllowBackground: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = state.capabilities
    val yes = stringResource(R.string.yes)
    val no = stringResource(R.string.no)

    fun yn(value: Boolean) = if (value) yes else no
    Column(
        modifier = modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = state.nameText,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.setup_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.originIdText,
            onValueChange = onOriginIdChange,
            label = { Text(stringResource(R.string.setup_origin_id)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.setup_caps_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.setup_caps_ext_adv, yn(caps.hasExtendedAdvertising)))
        Text(stringResource(R.string.setup_caps_2m, yn(caps.has2mPhy)))
        Text(stringResource(R.string.setup_caps_coded, yn(caps.hasCodedPhy)))
        Text(stringResource(R.string.setup_caps_max_len, caps.maxAdvertisingDataLength))
        if (!caps.canParticipate) Warning(stringResource(R.string.setup_no_ext_adv))
        if (state.missingPermissions.isNotEmpty()) {
            Warning(stringResource(R.string.setup_permissions_missing, state.missingPermissions.joinToString()))
            Button(onClick = onGrantPermissions) { Text(stringResource(R.string.setup_grant)) }
        }
        if (!state.isBluetoothOn) Warning(stringResource(R.string.setup_bluetooth_off))
        if (!state.isLocationOk) Warning(stringResource(R.string.setup_location_off))
        if (!state.isBatteryUnrestricted) {
            Warning(stringResource(R.string.setup_battery_restricted))
            Button(onClick = onAllowBackground) { Text(stringResource(R.string.setup_allow_background)) }
        }
        Button(onClick = onStart, enabled = state.canStart, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.setup_start))
        }
    }
}

@Composable
private fun Warning(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error)
}
