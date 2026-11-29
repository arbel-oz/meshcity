package com.citymesh.poc.radio

import android.bluetooth.BluetoothAdapter
import com.citymesh.poc.contract.Capabilities

/** Reads what the Bluetooth controller supports. See SPEC §6.4. */
object CapabilityProbe {
    /** Returns the adapter's capabilities; all false if there is no adapter. */
    fun probe(adapter: BluetoothAdapter?): Capabilities {
        if (adapter == null) return Capabilities(false, false, false, 0)
        return Capabilities(
            hasExtendedAdvertising = adapter.isLeExtendedAdvertisingSupported,
            has2mPhy = adapter.isLe2MPhySupported,
            hasCodedPhy = adapter.isLeCodedPhySupported,
            maxAdvertisingDataLength = adapter.leMaximumAdvertisingDataLength,
        )
    }
}
