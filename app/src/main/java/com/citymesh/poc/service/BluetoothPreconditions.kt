package com.citymesh.poc.service

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager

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

    /** Optional, for the position log (SPEC §7.7); Android wants both asked together. */
    val LOCATION_PERMISSIONS: List<String> =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    /** True if the app may read the exact position. */
    fun hasLocationPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Required permissions not granted yet. */
    fun missingPermissions(context: Context): List<String> =
        requiredPermissions().filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    /** True if Bluetooth exists and is switched on. */
    fun isBluetoothOn(context: Context): Boolean =
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    /** True if location is not needed (API 31+) or the system Location switch is on (BLE scans need it on API ≤ 30). */
    fun isLocationOkForScan(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || isLocationOn(context)

    /** True if the system Location switch is on. */
    fun isLocationOn(context: Context): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    /** True if every permission the mesh needs is granted. Notifications are optional. */
    fun hasPermissions(context: Context): Boolean =
        (missingPermissions(context) - Manifest.permission.POST_NOTIFICATIONS).isEmpty()

    /** True if Android does not limit the app in the background. */
    fun isBatteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** True if the mesh can start now. */
    fun isReady(context: Context): Boolean =
        hasPermissions(context) && isBluetoothOn(context) && isLocationOkForScan(context)
}
