package com.citymesh.poc.service

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.GeoPosition
import com.citymesh.poc.contract.LocationLog
import com.citymesh.poc.contract.MeshEvent
import kotlin.math.ceil

/**
 * [LocationLog] on Android's [LocationManager] (SPEC §7.7). All work runs on the main thread;
 * public calls only post to it. A missing permission or fix is logged and never stops a run.
 *
 * @param isAllowedByService false if Android started the mesh service without access to location.
 */
class LocationLogger(
    private val context: Context,
    private val clock: Clock,
    private val eventSink: EventSink,
    private val isAllowedByService: () -> Boolean,
) : LocationLog {
    private val handler = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(LocationManager::class.java)
    private var isOn = false
    private var isClosed = false
    private var isListening = false
    private var newest: Location? = null

    // Every method is overridden: before Android 11 the system calls them without a default.
    private val listener =
        object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (ageMs(location) <= INTERVAL_MS) newest = location
            }

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit

            @Deprecated("Called by Android 9 and lower")
            override fun onStatusChanged(
                provider: String?,
                status: Int,
                extras: Bundle?,
            ) = Unit
        }

    private val tick =
        object : Runnable {
            override fun run() {
                // Again on every tick, because the permission or the switch can change during a run.
                if (!isListening) listen()
                logNewest()
                handler.postDelayed(this, INTERVAL_MS)
            }
        }

    override fun start() {
        handler.post {
            if (isOn || isClosed) return@post
            isOn = true
            newest = null
            listen()
            handler.postDelayed(tick, INTERVAL_MS)
        }
    }

    override fun stop() {
        handler.post {
            isOn = false
            handler.removeCallbacks(tick)
            if (isListening) manager?.removeUpdates(listener)
            isListening = false
        }
    }

    /** Stops for good: a run that was just being armed cannot switch location on again. */
    fun close() {
        handler.post { isClosed = true }
        stop()
    }

    @SuppressLint("MissingPermission") // problem() checks it, and a late refusal is caught.
    private fun listen() {
        val locationManager = manager ?: return
        if (problem() != null) return
        try {
            val isFusedThere =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    LocationManager.FUSED_PROVIDER in locationManager.allProviders
            if (isFusedThere && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val request =
                    LocationRequest.Builder(INTERVAL_MS).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).build()
                locationManager.requestLocationUpdates(
                    LocationManager.FUSED_PROVIDER,
                    request,
                    context.mainExecutor,
                    listener,
                )
            } else if (LocationManager.GPS_PROVIDER in locationManager.allProviders) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    INTERVAL_MS,
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
            } else {
                return
            }
            isListening = true
        } catch (e: SecurityException) {
            Log.w(TAG, "Location refused", e)
        }
    }

    private fun logNewest() {
        val location = newest
        val detail =
            if (location != null) {
                val accuracyM = if (location.hasAccuracy()) ceil(location.accuracy).toInt() else UNKNOWN_ACCURACY_M
                val position = GeoPosition.ofDegrees(location.latitude, location.longitude, accuracyM)
                "${position.describe()};ageMs=${ageMs(location)}"
            } else {
                "unavailable=${problem() ?: "no_fix"}"
            }
        eventSink.log(MeshEvent(localTsMs = clock.nowMs(), event = EventType.LOCATION, detail = detail))
    }

    private fun problem(): String? =
        when {
            !BluetoothPreconditions.hasLocationPermission(context) -> "no_permission"
            !BluetoothPreconditions.isLocationOn(context) -> "location_off"
            !isAllowedByService() -> "open_app"
            else -> null
        }

    private fun ageMs(location: Location): Long =
        (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000

    private companion object {
        const val TAG = "MeshCity/LocationLogger"
        const val INTERVAL_MS = Constants.LOCATION_INTERVAL_SEC * 1_000L
        const val UNKNOWN_ACCURACY_M = 10_000
    }
}
