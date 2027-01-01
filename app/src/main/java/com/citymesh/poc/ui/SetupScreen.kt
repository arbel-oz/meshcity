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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.citymesh.poc.R

/** Setup: name, originId, capability results (folded), permissions, Bluetooth (ARCHITECTURE §7). Stateless. */
@Composable
fun SetupScreen(
    state: SetupState,
    onNameChange: (String) -> Unit,
    onOriginIdChange: (String) -> Unit,
    onGrantPermissions: () -> Unit,
    onAllowBackground: () -> Unit,
    onAllowLocation: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val caps = state.capabilities
    val yes = stringResource(R.string.yes)
    val no = stringResource(R.string.no)
    var isShowingCaps by rememberSaveable { mutableStateOf(false) }

    fun yn(value: Boolean) = if (value) yes else no
    Column(
        modifier = modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.setup_title),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(stringResource(R.string.setup_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            supportingText = { Text(stringResource(R.string.setup_origin_id_help)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!caps.canParticipate) Warning(stringResource(R.string.setup_no_ext_adv))
        if (state.missingPermissions.isNotEmpty()) {
            Text(stringResource(R.string.setup_permissions_missing))
            Button(onClick = onGrantPermissions) { Text(stringResource(R.string.setup_grant)) }
        }
        if (!state.isBluetoothOn) Warning(stringResource(R.string.setup_bluetooth_off))
        if (!state.isLocationOk) Warning(stringResource(R.string.setup_location_off))
        if (!state.isBatteryUnrestricted) {
            Text(stringResource(R.string.setup_battery_restricted))
            Button(onClick = onAllowBackground) { Text(stringResource(R.string.setup_allow_background)) }
        }
        LocationSection(state.location, onAllowLocation)
        Button(onClick = onStart, enabled = state.canStart, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.setup_start))
        }
        TextButton(onClick = { isShowingCaps = !isShowingCaps }) {
            Text(stringResource(if (isShowingCaps) R.string.setup_caps_hide else R.string.setup_caps_show))
        }
        if (isShowingCaps) {
            Text(stringResource(R.string.setup_caps_ext_adv, yn(caps.hasExtendedAdvertising)))
            Text(stringResource(R.string.setup_caps_2m, yn(caps.has2mPhy)))
            Text(stringResource(R.string.setup_caps_coded, yn(caps.hasCodedPhy)))
            Text(stringResource(R.string.setup_caps_max_len, caps.maxAdvertisingDataLength))
        }
    }
}

@Composable
private fun Warning(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error)
}
