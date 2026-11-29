package com.citymesh.poc.contract

/**
 * Everything the CSV header lines need (SPEC §8.1). Built by `run/` at ARMED and passed to
 * [RunLog.openRun].
 */
data class RunHeader(
    val formatVersion: Int,
    val appVersionCode: Int,
    val runId: Int,
    val originId: Int,
    val isCoordinator: Boolean,
    val model: String,
    val androidSdk: Int,
    val clockOffsetMs: Long?,
    val capabilities: Capabilities,
    val startAtMs: Long,
    val config: RunConfig,
    val rosterIds: List<Int>,
)
