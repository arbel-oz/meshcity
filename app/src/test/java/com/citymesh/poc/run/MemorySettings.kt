package com.citymesh.poc.run

import com.citymesh.poc.contract.DeviceSettings

/** In-memory settings. */
class MemorySettings(
    override var originId: Int?,
    override var lastRunId: Int = 0,
) : DeviceSettings
