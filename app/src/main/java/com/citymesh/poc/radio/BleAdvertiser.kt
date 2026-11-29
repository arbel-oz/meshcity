package com.citymesh.poc.radio

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertisingSet
import android.bluetooth.le.AdvertisingSetCallback
import android.bluetooth.le.AdvertisingSetParameters
import android.bluetooth.le.BluetoothLeAdvertiser
import android.os.Handler
import android.os.ParcelUuid
import android.util.Log
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower

/**
 * Starts one non-connectable Extended Advertising set per burst (SPEC §6.1). All callbacks run on
 * [handler]'s thread. When `duration` expires Android only disables the set (`onAdvertisingEnabled`
 * false) and it keeps its controller slot, so the set is then stopped explicitly; the burst ends
 * at `onAdvertisingSetStopped`. A safety timer at the planned end + [SAFETY_MARGIN_MS] makes sure
 * no slot is ever lost, even if a callback never arrives.
 */
@SuppressLint("MissingPermission") // MeshService starts the radio only after permissions are granted.
class BleAdvertiser(
    private val advertiser: BluetoothLeAdvertiser,
    private val handler: Handler,
) {
    private val running = mutableSetOf<BurstCallback>()

    /**
     * Starts [item]. [onStart] gets the outcome once; [onEnd] is called once when a started burst
     * has finished and its set is released.
     */
    fun start(
        item: BurstItem,
        onStart: (StartOutcome) -> Unit,
        onEnd: () -> Unit,
    ) {
        val callback = BurstCallback(onStart, onEnd)
        running += callback
        val data =
            AdvertiseData
                .Builder()
                .addServiceData(SERVICE_UUID, item.bytes)
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .build()
        try {
            advertiser.startAdvertisingSet(
                parameters(item),
                data,
                null,
                null,
                null,
                item.params.burstMs / 10,
                0,
                callback,
                handler,
            )
        } catch (e: SecurityException) {
            failLater(callback, "security_exception")
            return
        } catch (e: IllegalArgumentException) {
            failLater(callback, "illegal_argument")
            return
        } catch (e: IllegalStateException) {
            failLater(callback, "adapter_off")
            return
        }
        handler.postDelayed({ callback.onSafetyTimer() }, item.params.burstMs + SAFETY_MARGIN_MS)
    }

    /** Stops every running set. Their `onEnd` is not called; the caller resets its counters. */
    fun stopAll() {
        running.toList().forEach { it.cancel() }
        running.clear()
    }

    // Reported asynchronously so the burst queue never re-enters its own start loop.
    private fun failLater(
        callback: BurstCallback,
        detail: String,
    ) {
        handler.post { callback.reportStart(StartOutcome.Failed(detail)) }
    }

    private fun parameters(item: BurstItem): AdvertisingSetParameters {
        val secondary = phyOf(item.params.secondaryPhy)
        val primary =
            if (secondary == BluetoothDevice.PHY_LE_CODED) BluetoothDevice.PHY_LE_CODED else BluetoothDevice.PHY_LE_1M
        return AdvertisingSetParameters
            .Builder()
            .setLegacyMode(false)
            .setConnectable(false)
            .setScannable(false)
            .setInterval(Constants.ADV_INTERVAL_UNITS)
            .setTxPowerLevel(txPowerOf(item.params.txPower))
            .setPrimaryPhy(primary)
            .setSecondaryPhy(secondary)
            .build()
    }

    private inner class BurstCallback(
        private val onStart: (StartOutcome) -> Unit,
        private val onEnd: () -> Unit,
    ) : AdvertisingSetCallback() {
        private var started = false
        private var reported = false
        private var ended = false
        private var stopRequested = false
        private var cancelled = false

        fun reportStart(outcome: StartOutcome) {
            if (reported || cancelled) return
            reported = true
            started = outcome == StartOutcome.Started
            if (!started) running -= this
            onStart(outcome)
        }

        fun onSafetyTimer() {
            if (!reported) {
                stopSet()
                reportStart(StartOutcome.Failed("start_timeout"))
            } else {
                forceStop()
            }
        }

        fun cancel() {
            cancelled = true
            stopSet()
        }

        fun forceStop() {
            if (!started || ended || stopRequested) return
            stopRequested = true
            stopSet()
            // If the stack never confirms the stop, release the slot anyway.
            handler.postDelayed({ finish() }, SAFETY_MARGIN_MS)
        }

        private fun stopSet() {
            try {
                advertiser.stopAdvertisingSet(this)
            } catch (e: SecurityException) {
                Log.w(TAG, "stopAdvertisingSet denied", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "stopAdvertisingSet with adapter off", e)
            }
        }

        private fun finish() {
            if (!started || ended || cancelled) return
            ended = true
            running -= this
            onEnd()
        }

        override fun onAdvertisingSetStarted(
            advertisingSet: AdvertisingSet?,
            txPower: Int,
            status: Int,
        ) {
            val outcome =
                when (status) {
                    AdvertisingSetCallback.ADVERTISE_SUCCESS -> StartOutcome.Started
                    AdvertisingSetCallback.ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> StartOutcome.TooMany
                    else -> StartOutcome.Failed("status=$status")
                }
            reportStart(outcome)
        }

        override fun onAdvertisingEnabled(
            advertisingSet: AdvertisingSet?,
            enable: Boolean,
            status: Int,
        ) {
            // Duration expired: the set is disabled but still registered, so release it.
            if (!enable) forceStop()
        }

        override fun onAdvertisingSetStopped(advertisingSet: AdvertisingSet?) {
            finish()
        }
    }

    private companion object {
        const val SAFETY_MARGIN_MS = 1_000L
        const val TAG = "MeshCity/BleAdvertiser"
        val SERVICE_UUID: ParcelUuid = ParcelUuid.fromString(Constants.SERVICE_UUID_STRING)

        fun phyOf(phy: SecondaryPhy): Int =
            when (phy) {
                SecondaryPhy.PHY_1M -> BluetoothDevice.PHY_LE_1M
                SecondaryPhy.PHY_2M -> BluetoothDevice.PHY_LE_2M
                SecondaryPhy.PHY_CODED -> BluetoothDevice.PHY_LE_CODED
            }

        fun txPowerOf(power: TxPower): Int =
            when (power) {
                TxPower.ULTRA_LOW -> AdvertisingSetParameters.TX_POWER_ULTRA_LOW
                TxPower.LOW -> AdvertisingSetParameters.TX_POWER_LOW
                TxPower.MEDIUM -> AdvertisingSetParameters.TX_POWER_MEDIUM
                TxPower.HIGH -> AdvertisingSetParameters.TX_POWER_HIGH
            }
    }
}
