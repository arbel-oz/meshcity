# MeshCity PoC — Architecture

Approved by Arbel on 2026-11-29. Changes only through a `question` issue answered by both
humans (see `AGENTS.md`).

## 1. Goal

An Android **experiment app**, not a chat app. It measures how many phones and how many
messages a BLE mesh built on connectionless Extended Advertising can carry before it fails or
becomes too slow.

Deadline: **Wednesday 2026-12-02**, 15 Android phones.

The experiment answers, per run:

- Did every message reach every phone? How many failed, and on which phones?
- How long did delivery take (median, p95, max), by number of hops?
- What did it cost: transmissions per message, suppressed relays, queue depth?

Runs are repeated with more phones and higher rates until delivery drops below 99 % or p95
latency passes the humans' limit.

### Out of scope

Encryption, proof-of-work, token bucket, BLE ID rotation, Hebrew text, iPhone, GATT, DTN,
`destId` (every message goes to everyone), simulators, a chat UI.

## 2. How the mesh works

- Every phone is an **ambassador**: it sends its own messages and relays everyone else's.
- A packet is a single 220-byte Extended Advertising PDU, with no fragmentation. The primary
  channels (37/38/39) carry a short pointer (AuxPtr) and the controller moves the packet to a
  secondary channel it chooses. The app chooses only PHY, interval, duration and power.
- **Burst instead of ACK**: each packet is advertised for `burstMs` (default 2 s) every 100 ms,
  so about 20 copies. Nobody acknowledges. With `resendMax` on (off by default) a sender that hears
  nobody repeat its message sends it again (SPEC §5.6).
- **Relay rule** (inspired by Meshtastic managed flooding): a phone that receives a new packet
  waits a delay that is short for weak signals and long for strong ones. If during that wait it
  hears `k` other phones relay the same packet, it stays silent. Otherwise it relays with
  `ttl − 1`.
- Duplicate filter: `(type, runId, originId, seq)`.

## 3. Libraries (no others)

| Area | Choice |
|---|---|
| Language / build | Kotlin 2.x, minSdk 26, targetSdk 35, Gradle Kotlin DSL, version catalog `gradle/libs.versions.toml` |
| BLE | Android framework API directly (`BluetoothLeAdvertiser`, `AdvertisingSet`, `BluetoothLeScanner`) |
| Async | `kotlinx-coroutines-android` |
| UI | Jetpack Compose (BOM), Material3, `activity-compose`, `lifecycle-runtime-compose` |
| Cache | `androidx.collection` (`LruCache`, works in JVM tests) |
| DI | None; manual wiring in `MeshApp` |
| SNTP | Own small client over `DatagramSocket` |
| Format / lint | Spotless + ktlint, enforced in CI |
| Tests | JUnit 4, `kotlinx-coroutines-test` |
| Analysis | Python 3.11+, pandas, plotly; ruff, pytest |
| CI | GitHub Actions |

Clean-room: Meshtastic and bitchat-android are read for ideas only (GPL-3.0, never copied).

## 4. Code layout

```
app/src/main/java/com/citymesh/poc/
  MeshApp.kt          Application; builds the AppGraph                  claude
  contract/           shared types and interfaces                       shared
    Constants.kt, Packet.kt, PacketType.kt, RunConfig.kt, Capabilities.kt,
    MeshEvent.kt, EventType.kt, EventSink.kt, Radio.kt,
    MeshEngineApi.kt, RunControllerApi.kt, LiveStatsApi.kt, Clock.kt, AppGraph.kt
  packet/             PacketCodec, PayloadPattern, ControlPayload, HelloPayload   claude
  engine/             MeshEngine, DedupGate, TtlGate, RssiGate, RelayScheduler    claude
  radio/              BleRadio, BurstQueue, BleAdvertiser, BleScanner, CapabilityProbe  claude
  service/            MeshService (foreground, connectedDevice), BootReceiver, AdbReceiver        claude
  run/                RunController, Roster, PhoneRegistry, MeshClock, ResultInbox, TrafficGenerator, ClockSync, SntpClient  gemini
  metrics/            EventLogger (CSV), LiveStats, ResultCollector, ResultAnalyzer, ResultFormat, CompositeEventSink    gemini
  ui/                 MainActivity, SetupScreen, RunScreen               gemini
tools/
  collect_logs.sh                                                        gemini
  analysis/analyze_run.py, analysis/analyze_sweep.py, tests/             gemini
docs/samples/run_0001/   sample CSVs for analysis development           shared
```

`packet`, `engine`, `run` (except `SntpClient`) and `metrics` (except file I/O) are pure Kotlin
with no Android imports, so they run in JVM unit tests. Time comes from `contract.Clock`,
randomness from an injected `kotlin.random.Random`.

## 5. Contracts between the two halves

Defined in `contract/` by task C1. Summary (exact signatures are in the code):

```kotlin
interface Radio {                       // radio/ implements; engine/ uses
    val capabilities: Capabilities
    val queueDepth: Int
    fun start(onReceive: (bytes: ByteArray, rssiDbm: Int, atMs: Long) -> Unit)
    fun enqueue(bytes: ByteArray, params: BurstParams, tag: BurstTag)
    fun stop()
}

interface EventSink { fun log(event: MeshEvent) }   // metrics/ implements; everyone logs

interface MeshEngineApi {               // engine/ implements; run/ uses
    fun beginRun(runId: Int, config: RunConfig)   // at ARMED: clear dedup, use run params
    fun endRun()                                  // at DONE: back to defaults
    fun sendData(runId: Int, seq: Long)           // builds DATA, enqueues, logs SENT
    fun sendHello(runId: Int, status: HelloStatus)
    fun sendControl(runId: Int, message: ControlMessage)
    fun setControlListener(listener: (ReceivedControl) -> Unit)  // first reception of HELLO/CONTROL
}

interface RunControllerApi { /* state StateFlow, setCoordinator(), setExpected(), startRuns(configs),
                                startWithoutMissing(), stopRuns() */ }
interface RunResultSource  { /* metrics/ implements; this phone's result of the last run */ }
interface LiveStatsApi     { /* StateFlow of counters for the UI */ }

class AppGraph(engine, radio, runController, liveStats, eventSink, clock, myId)  // built by MeshApp
```

Data flow:

```
UI ──> RunController ──> MeshEngineApi ──> Radio (BurstQueue → AdvertisingSet)
                                ▲                         │
                                └──── onReceive ◄── Scanner
everyone ──> EventSink = CompositeEventSink(EventLogger CSV, LiveStats, ResultCollector)
```

`STATS` events are emitted by the engine every second. `PHASE` events by the run controller.

## 6. Android specifics

- `MeshService`: foreground service, `foregroundServiceType="connectedDevice|location"`, holds the
  graph alive. The location type is used only when location is granted and Android allows it. Inspired by bitchat-android's service handling (ideas only).
- Permissions: `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_ADVERTISE`,
  `BLUETOOTH_CONNECT`; on API ≤ 30 `BLUETOOTH`, `BLUETOOTH_ADMIN`; `ACCESS_FINE_LOCATION` and
  `ACCESS_COARSE_LOCATION` (needed for scanning on API ≤ 30, optional for `gpsLog` above it),
  `FOREGROUND_SERVICE_LOCATION`;
  `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `INTERNET`
  (SNTP only).
- During experiments the Run screen keeps the screen on, so Doze is not a variable.
- Logs go to `getExternalFilesDir(null)/runs/` and are pulled with `tools/collect_logs.sh`.

## 7. UI (minimal)

- **Setup**: name, originId (1–15, stored), battery exemption, capability results (red warning without extended
  advertising), permission requests.
- **Run**: Coordinator switch; for the coordinator the phone list, a queue of runs, a config form
  with every `[P]` parameter from `docs/SPEC.md`, Start and Stop for all phones; live counters (sent, unique received /
  expected, duplicates, relayed, suppressed, queue depth, phase, runId); Export (share CSV).

## 8. Experiment series

| Series | Varies | Fixed |
|---|---|---|
| A — load | phones 3, 5, 8, 10, 15 × rate 0.2, 0.5, 1, 2, 5 /s | defaults |
| B — burst length | `burstMs` 500, 1000, 1500, 2000, 3000 | e.g. 10 phones × 1 /s |
| C — suppression | `k` 1, 2, 3, 4 | same |
| D — PHY | 1M, 2M, CODED | same |

Stop criterion per series: delivery < 99 % or p95 latency above the humans' limit.
Multi-hop indoors: lower `txPower` or set `minRssi`, or spread the phones physically.
