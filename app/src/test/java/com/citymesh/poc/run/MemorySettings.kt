package com.citymesh.poc.run

import com.citymesh.poc.contract.DeviceSettings

/** In-memory settings. */
class MemorySettings(
    override var originId: Int?,
    override var lastRunId: Int = 0,
    override var isCoordinator: Boolean = false,
    override val installId: Long = originId?.toLong() ?: 0,
) : DeviceSettings {
    override var openRunId: Int = 0
    override var name: String = "phone $originId"
}
