package com.citymesh.poc.service

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * What must be true before the mesh can start: runtime permissions granted and Bluetooth on.
 * The Setup screen uses [missingPermissions] to request them; [MeshService] checks [isReady].
 */
object BluetoothPreconditions {
    /** Runtime permissions this Android version needs (ARCHITECTURE §6). */
    fun requiredPermissions(): List<String> =
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

    /** Required permissions not granted yet. */
    fun missingPermissions(context: Context): List<String> =
        requiredPermissions().filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    /** True if Bluetooth exists and is switched on. */
    fun isBluetoothOn(context: Context): Boolean =
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    /** True if the mesh can start now. Notifications are optional for that. */
    fun isReady(context: Context): Boolean {
        val missing = missingPermissions(context) - Manifest.permission.POST_NOTIFICATIONS
        return missing.isEmpty() && isBluetoothOn(context)
    }
}
