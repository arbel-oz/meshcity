package com.citymesh.poc.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.citymesh.poc.MeshApp
import com.citymesh.poc.R

/**
 * Foreground service (`connectedDevice`) that keeps the mesh alive while the app runs
 * (ARCHITECTURE §6). Starting it starts the radio and engine through [MeshApp]; stopping it stops
 * them. Idea from bitchat-android's service handling; no code was copied.
 */
class MeshService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // startForeground must be called after startForegroundService, even when we stop at once.
        if (!startInForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!BluetoothPreconditions.isReady(this)) {
            Log.w(TAG, "Bluetooth off or permissions missing; not starting the mesh")
            stopSelf()
            return START_NOT_STICKY
        }
        (application as MeshApp).startMesh()
        // Not sticky: a background restart could not start a foreground service on API 31+.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        (application as MeshApp).stopMesh()
        super.onDestroy()
    }

    /** Returns false if Android refused the foreground start (e.g. permissions missing on API 34+). */
    private fun startInForeground(): Boolean {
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
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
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
    }

    /** Start and stop helpers for the UI. */
    companion object {
        private const val TAG = "MeshCity/MeshService"
        private const val CHANNEL_ID = "mesh"
        private const val NOTIFICATION_ID = 1

        /** Starts the service (and the mesh). Returns false if [BluetoothPreconditions.isReady] is false. */
        fun start(context: Context): Boolean {
            if (!BluetoothPreconditions.isReady(context)) return false
            context.startForegroundService(Intent(context, MeshService::class.java))
            return true
        }

        /** Stops the service (and the mesh). */
        fun stop(context: Context) {
            context.stopService(Intent(context, MeshService::class.java))
        }
    }
}
