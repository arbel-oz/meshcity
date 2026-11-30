package com.citymesh.poc.run

import com.citymesh.poc.contract.Capabilities

/** Fixed facts about this phone for the CSV header (SPEC §8.1). */
data class DeviceInfo(
    val model: String,
    val androidSdk: Int,
    val appVersionCode: Int,
    val capabilities: Capabilities,
)
