package com.citymesh.poc.ui

import android.Manifest
import com.citymesh.poc.contract.Capabilities

/** What the Setup screen shows. */
data class SetupState(
    val originIdText: String,
    val capabilities: Capabilities,
    val missingPermissions: List<String>,
    val isBluetoothOn: Boolean,
    val isLocationOk: Boolean,
) {
    /** The typed originId if it is 1..15. */
    val originId: Int? get() = originIdText.trim().toIntOrNull()?.takeIf { it in 1..15 }

    /** True if everything is in place to start the mesh. */
    val canStart: Boolean
        get() =
            originId != null &&
                capabilities.canParticipate &&
                missingPermissions.none { it != Manifest.permission.POST_NOTIFICATIONS } &&
                isBluetoothOn &&
                isLocationOk
}
