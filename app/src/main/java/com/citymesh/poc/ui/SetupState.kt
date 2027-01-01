package com.citymesh.poc.ui

import android.Manifest
import com.citymesh.poc.contract.Capabilities

/** What the Setup screen shows. */
data class SetupState(
    val nameText: String,
    val originIdText: String,
    val capabilities: Capabilities,
    val missingPermissions: List<String>,
    val isBluetoothOn: Boolean,
    val isLocationOk: Boolean,
    val isBatteryUnrestricted: Boolean,
    val location: LocationState,
) {
    /** The typed originId if it is 1..15. */
    val originId: Int? get() = originIdText.trim().toIntOrNull()?.takeIf { it in 1..15 }

    /** The typed name without surrounding spaces. */
    val name: String get() = nameText.trim()

    /** True if everything is in place to start the mesh. */
    val canStart: Boolean
        get() =
            originId != null &&
                name.isNotEmpty() &&
                capabilities.canParticipate &&
                missingPermissions.none { it != Manifest.permission.POST_NOTIFICATIONS } &&
                isBluetoothOn &&
                isLocationOk
}
