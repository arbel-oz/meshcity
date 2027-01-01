package com.citymesh.poc.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.citymesh.poc.R

/** Shows [state] and asks for the optional location permission. */
@Composable
internal fun LocationSection(
    state: LocationState,
    onAllowLocation: () -> Unit,
) {
    val text =
        when (state) {
            LocationState.NO_PERMISSION -> R.string.location_no_permission
            LocationState.OFF -> R.string.location_off
            LocationState.READY -> R.string.location_ready
        }
    Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state == LocationState.NO_PERMISSION) {
        OutlinedButton(onClick = onAllowLocation) { Text(stringResource(R.string.location_allow)) }
    }
}
