package com.citymesh.poc.service

import android.content.Context
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.DeviceSettings

/** [DeviceSettings] stored in SharedPreferences. */
class PrefsDeviceSettings(
    context: Context,
) : DeviceSettings {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    override var originId: Int?
        get() = prefs.getInt(KEY_ORIGIN_ID, 0).takeIf { it in 1..Constants.MAX_ORIGIN_ID }
        set(value) {
            require(value == null || value in 1..Constants.MAX_ORIGIN_ID) { "originId out of range: $value" }
            prefs.edit().putInt(KEY_ORIGIN_ID, value ?: 0).apply()
        }

    override var lastRunId: Int
        get() = prefs.getInt(KEY_LAST_RUN_ID, 0)
        set(value) {
            prefs.edit().putInt(KEY_LAST_RUN_ID, value).apply()
        }

    private companion object {
        const val FILE = "meshcity"
        const val KEY_ORIGIN_ID = "originId"
        const val KEY_LAST_RUN_ID = "lastRunId"
    }
}
