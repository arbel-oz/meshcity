package com.citymesh.poc.contract

/**
 * The app's object graph, built once by `MeshApp` (manual DI, ARCHITECTURE §3).
 * The UI reads everything it needs from here.
 */
class AppGraph(
    val settings: DeviceSettings,
    val clock: Clock,
    val capabilities: Capabilities,
    val eventSink: EventSink,
    val engine: MeshEngineApi,
    val runController: RunControllerApi,
    val liveStats: LiveStatsApi,
)
