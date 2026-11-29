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
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.SecondaryPhy
import com.citymesh.poc.contract.TxPower

/**
 * Starts one non-connectable Extended Advertising set per burst (SPEC §6.1). All callbacks run on
 * [handler]'s thread. A burst ends when the controller reports the duration expired (set disabled
 * or stopped) or, as a safety net, [SAFETY_MARGIN_MS] after the planned end.
 */
@SuppressLint("MissingPermission") // MeshService starts the radio only after permissions are granted.
class BleAdvertiser(
    private val advertiser: BluetoothLeAdvertiser,
    private val handler: Handler,
) {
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
            callback.reportStart(StartOutcome.Failed("security_exception"))
            return
        } catch (e: IllegalArgumentException) {
            callback.reportStart(StartOutcome.Failed("illegal_argument"))
            return
        }
        handler.postDelayed({ callback.forceStop() }, item.params.burstMs + SAFETY_MARGIN_MS)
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

        fun reportStart(outcome: StartOutcome) {
            if (reported) return
            reported = true
            started = outcome == StartOutcome.Started
            onStart(outcome)
        }

        fun forceStop() {
            if (!started || ended || stopRequested) return
            stopRequested = true
            try {
                advertiser.stopAdvertisingSet(this)
            } catch (e: SecurityException) {
                finish()
            }
            // If the stack never confirms the stop, release the slot anyway.
            handler.postDelayed({ finish() }, SAFETY_MARGIN_MS)
        }

        private fun finish() {
            if (!started || ended) return
            ended = true
            onEnd()
        }

        override fun onAdvertisingSetStarted(
            advertisingSet: AdvertisingSet?,
            txPower: Int,
            status: Int,
        ) {
            val outcome =
                when (status) {
                    ADVERTISE_SUCCESS -> StartOutcome.Started
                    ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> StartOutcome.TooMany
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
