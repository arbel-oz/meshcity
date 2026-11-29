package com.citymesh.poc.metrics

import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunHeader

/** A header for tests. */
fun testHeader(runId: Int = 7): RunHeader =
    RunHeader(
        formatVersion = CsvFormat.FORMAT_VERSION,
        appVersionCode = 1,
        runId = runId,
        originId = 3,
        isCoordinator = false,
        model = "Google Pixel 7",
        androidSdk = 34,
        clockOffsetMs = null,
        capabilities = Capabilities(true, true, false, 1650),
        startAtMs = 1_764_441_615_000,
        config = RunConfig.DEFAULT,
        rosterIds = listOf(3, 1, 2),
    )
