package com.citymesh.poc.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.citymesh.poc.MeshApp

/** Starts the mesh after a reboot if it was running before, so nobody has to open the app. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as MeshApp
        if (app.settings.canAutoStart) MeshService.start(context, isAppVisible = false)
    }
}
