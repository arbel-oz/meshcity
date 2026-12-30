package com.citymesh.poc.radio

import android.annotation.SuppressLint
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.Handler
import android.os.ParcelUuid
import android.os.SystemClock
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.ReceiveListener

/**
 * Continuous scan for our Service Data (SPEC §6.3). Restarted every [REFRESH_INTERVAL_MS], because
 * Android may weaken scans that run for a long time. After a failure it is retried at most once per
 * [RESTART_MIN_INTERVAL_MS], because Android allows only 5 starts per 30 s.
 */
@SuppressLint("MissingPermission") // MeshService starts the radio only after permissions are granted.
class BleScanner(
    private val scanner: BluetoothLeScanner,
    private val handler: Handler,
    private val clock: Clock,
    private val onError: (detail: String) -> Unit,
) {
    private var listener: ReceiveListener? = null
    private var lastStartUptimeMs = Long.MIN_VALUE / 2

    private val callback =
        object : ScanCallback() {
            override fun onScanResult(
                callbackType: Int,
                result: ScanResult,
            ) {
                deliver(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach(::deliver)
            }

            override fun onScanFailed(errorCode: Int) {
                onError("code=$errorCode")
                if (errorCode != ScanCallback.SCAN_FAILED_ALREADY_STARTED) scheduleRestart()
            }
        }

    /** Starts scanning and sends every matching advertisement to [listener]. */
    fun start(listener: ReceiveListener) {
        this.listener = listener
        startScan()
    }

    /** Stops scanning. */
    fun stop() {
        listener = null
        handler.removeCallbacksAndMessages(RESTART_TOKEN)
        stopScan()
    }

    private fun stopScan() {
        try {
            scanner.stopScan(callback)
        } catch (e: SecurityException) {
            onError("stop_security_exception")
        } catch (e: IllegalStateException) {
            onError("stop_adapter_off")
        }
    }

    private fun deliver(result: ScanResult) {
        val bytes = result.scanRecord?.getServiceData(SERVICE_UUID) ?: return
        listener?.onReceive(bytes, result.rssi, clock.nowMs())
    }

    private fun startScan() {
        if (listener == null) return
        lastStartUptimeMs = SystemClock.uptimeMillis()
        val filter = ScanFilter.Builder().setServiceData(SERVICE_UUID, ByteArray(0)).build()
        val settings =
            ScanSettings
                .Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setLegacy(false)
                .setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
                .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
                .setReportDelay(0)
                .build()
        try {
            scheduleRefresh() // before starting, so a failure callback can replace it with a retry
            scanner.startScan(listOf(filter), settings, callback)
        } catch (e: SecurityException) {
            onError("start_security_exception")
            scheduleRestart()
        } catch (e: IllegalStateException) {
            onError("start_adapter_off")
            scheduleRestart()
        }
    }

    private fun scheduleRefresh() {
        handler.removeCallbacksAndMessages(RESTART_TOKEN)
        val refresh = {
            stopScan()
            startScan()
        }
        handler.postAtTime(refresh, RESTART_TOKEN, lastStartUptimeMs + REFRESH_INTERVAL_MS)
    }

    private fun scheduleRestart() {
        handler.removeCallbacksAndMessages(RESTART_TOKEN)
        handler.postAtTime({ startScan() }, RESTART_TOKEN, lastStartUptimeMs + RESTART_MIN_INTERVAL_MS)
    }

    private companion object {
        const val RESTART_MIN_INTERVAL_MS = 10_000L
        const val REFRESH_INTERVAL_MS = 240_000L // Android 16 and 17 weaken a scan after 5 min
        val RESTART_TOKEN = Any()
        val SERVICE_UUID: ParcelUuid = ParcelUuid.fromString(Constants.SERVICE_UUID_STRING)
    }
}
