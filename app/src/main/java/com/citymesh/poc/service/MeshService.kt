package com.citymesh.poc.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.citymesh.poc.MeshApp
import com.citymesh.poc.R

/**
 * Foreground service (`connectedDevice`, plus `location` when allowed) that keeps the mesh alive while the app runs
 * (ARCHITECTURE §6). Starting it starts the radio and engine through [MeshApp]; stopping it stops
 * them. It stays alive while Bluetooth is off and starts the mesh again when it is back on, and it
 * keeps the CPU awake, because run timers stop when the phone sleeps. Idea from bitchat-android's
 * service handling; no code was copied.
 */
class MeshService : Service() {
    private val app: MeshApp get() = application as MeshApp
    private var wakeLock: PowerManager.WakeLock? = null

    private val bluetoothReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_ON -> startMeshIfReady()
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF ->
                        app.stopMesh()
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(bluetoothReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // startForeground must be called after startForegroundService, even when we stop at once.
        if (!startInForeground(intent?.getBooleanExtra(EXTRA_IS_APP_VISIBLE, false) == true)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!BluetoothPreconditions.hasPermissions(this)) {
            Log.w(TAG, "Permissions missing; not starting the mesh")
            stopSelf()
            return START_NOT_STICKY
        }
        keepCpuAwake()
        startMeshIfReady()
        // Android may restart us in the background; that works with the battery exemption from Setup.
        return START_STICKY
    }

    private fun startMeshIfReady() {
        if (BluetoothPreconditions.isReady(this)) {
            app.startMesh()
        } else {
            Log.w(TAG, "Bluetooth or location is off; waiting")
        }
    }

    @SuppressLint("WakelockTimeout") // Held as long as the service runs, on purpose.
    private fun keepCpuAwake() {
        if (wakeLock != null) return
        val manager = getSystemService(PowerManager::class.java)
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MeshCity:mesh").apply { acquire() }
    }

    override fun onDestroy() {
        unregisterReceiver(bluetoothReceiver)
        wakeLock?.release()
        wakeLock = null
        app.stopMesh()
        app.canServiceUseLocation = false
        super.onDestroy()
    }

    /** Returns false if Android refused the foreground start (e.g. permissions missing on API 34+). */
    private fun startInForeground(isAppVisible: Boolean): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.service_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val notification =
            Notification
                .Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.service_notification_title))
                .setContentText(getString(R.string.service_notification_text))
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setOngoing(true)
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                    }
                }.build()
        // Android gives no location to a service started in the background, e.g. after a reboot (SPEC §7.7).
        val hasLocation =
            (isAppVisible || app.canServiceUseLocation) &&
                BluetoothPreconditions.hasLocationPermission(this) &&
                startForeground(notification, withLocation = true)
        app.canServiceUseLocation = hasLocation
        return hasLocation || startForeground(notification, withLocation = false)
    }

    private fun startForeground(
        notification: Notification,
        withLocation: Boolean,
    ): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val location = if (withLocation) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
                val types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or location
                startForeground(NOTIFICATION_ID, notification, types)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "startForeground refused", e)
            false
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException (API 31+) is an IllegalStateException.
            Log.w(TAG, "startForeground not allowed", e)
            false
        }

    /** Start and stop helpers for the UI. */
    companion object {
        private const val TAG = "MeshCity/MeshService"
        private const val CHANNEL_ID = "mesh"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_IS_APP_VISIBLE = "isAppVisible"

        /**
         * Starts the service; the mesh follows as soon as Bluetooth is on. Returns false if
         * permissions are missing. Only a start with [isAppVisible] may use location.
         */
        fun start(
            context: Context,
            isAppVisible: Boolean,
        ): Boolean {
            if (!BluetoothPreconditions.hasPermissions(context)) return false
            context.startForegroundService(
                Intent(context, MeshService::class.java).putExtra(EXTRA_IS_APP_VISIBLE, isAppVisible),
            )
            return true
        }

        /** Stops the service (and the mesh). */
        fun stop(context: Context) {
            context.stopService(Intent(context, MeshService::class.java))
        }
    }
}
