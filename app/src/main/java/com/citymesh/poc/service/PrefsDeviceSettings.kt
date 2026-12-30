package com.citymesh.poc.service

import android.content.Context
import com.citymesh.poc.contract.Constants
import com.citymesh.poc.contract.DeviceSettings
import kotlin.random.Random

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

    override var name: String
        get() = prefs.getString(KEY_NAME, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_NAME, value).apply()
        }

    override var isCoordinator: Boolean
        get() = prefs.getBoolean(KEY_IS_COORDINATOR, false)
        set(value) {
            prefs.edit().putBoolean(KEY_IS_COORDINATOR, value).apply()
        }

    override val installId: Long by lazy {
        if (!prefs.contains(KEY_INSTALL_ID)) {
            prefs.edit().putLong(KEY_INSTALL_ID, Random.nextLong(1L shl 32)).apply()
        }
        prefs.getLong(KEY_INSTALL_ID, 0)
    }

    /** True between Start and Stop mesh: the app then starts the mesh by itself. */
    var isMeshWanted: Boolean
        get() = prefs.getBoolean(KEY_IS_MESH_WANTED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_IS_MESH_WANTED, value).apply()
        }

    /** True if Setup is complete and the mesh should run. */
    val canAutoStart: Boolean get() = isMeshWanted && originId != null && name.isNotBlank()

    override var openRunId: Int
        get() = prefs.getInt(KEY_OPEN_RUN_ID, 0)
        set(value) {
            prefs.edit().putInt(KEY_OPEN_RUN_ID, value).apply()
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
        const val KEY_OPEN_RUN_ID = "openRunId"
        const val KEY_NAME = "name"
        const val KEY_IS_COORDINATOR = "isCoordinator"
        const val KEY_INSTALL_ID = "installId"
        const val KEY_IS_MESH_WANTED = "isMeshWanted"
    }
}
