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
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        if (!BluetoothPreconditions.isReady(this)) {
            Log.w(TAG, "Bluetooth off or permissions missing; not starting the mesh")
            stopSelf()
            return START_NOT_STICKY
        }
        (application as MeshApp).startMesh()
        return START_STICKY
    }

    override fun onDestroy() {
        (application as MeshApp).stopMesh()
        super.onDestroy()
    }

    private fun startInForeground() {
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
                .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    /** Start and stop helpers for the UI. */
    companion object {
        private const val TAG = "MeshCity/MeshService"
        private const val CHANNEL_ID = "mesh"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.citymesh.poc.STOP"

        /** Starts the service (and the mesh). Call after [BluetoothPreconditions.isReady]. */
        fun start(context: Context) {
            context.startForegroundService(Intent(context, MeshService::class.java))
        }

        /** Stops the service (and the mesh). */
        fun stop(context: Context) {
            context.startService(Intent(context, MeshService::class.java).setAction(ACTION_STOP))
        }
    }
}
