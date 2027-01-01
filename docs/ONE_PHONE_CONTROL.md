# One-phone control — design proposal

**Status:** Noam asked for one-phone control first and postponed log collection. Steps 1 and 2 and
the start-time part of section 7 are implemented on `feature/claude/one-phone-control`; for them
`docs/SPEC.md` is the exact contract and wins over this file. Section 8 (results) and control over
USB are implemented too (SPEC §7.5, §7.6). Not implemented: new latency offsets in the Python
analysis (section 7), sections 9 and 10. Arbel has not reviewed any of it yet. Numbers marked *(estimate)* have not been measured.

## 1. Goal

Each phone is set up once: name, number, permissions, Start. From then on the **coordinator**
does everything over Bluetooth: sees the phones, sets parameters, starts and stops runs, shows
results and collects all logs. No Wi-Fi and no internet.

Agreed by Noam:

- All phones run Android 10 (API 29) or newer.
- Phones may be brought near the coordinator to collect full logs.
- The coordinator is always the same phone.

Still manual: turning on a phone or its Bluetooth, and restarting the app if the phone's
manufacturer killed it.

## 2. Problems in today's code

| Problem | Cause |
|---|---|
| Phones miss a run | JOIN and START are each one burst, never repeated; JOIN is ignored outside IDLE |
| Restarting the mesh helps | Waiting bursts survive the end of a run; `maxSets` only ever goes down |
| START arrives late | One FIFO: START waits behind HELLOs and their relays |
| A run cannot be cancelled | There is no STOP message |
| Joined phones are invisible | The roster is shown only after START |
| Internet is needed | Clock sync uses SNTP |

## 3. Setup and staying alive

- Setup asks for a **name** (up to 24 UTF-8 bytes) and a **number** (`originId`, 1–15), then for
  permissions and the battery-optimisation exemption. The app creates a random u32 `installId`.
- When setup is complete, opening the app starts the mesh. It also starts after a reboot
  (`RECEIVE_BOOT_COMPLETED`).
- `MeshService` stays alive while Bluetooth is off and starts the radio when it comes back. It
  becomes `START_STICKY`.
- The Ready switch is removed: a phone that is set up is always ready. The coordinator role is
  stored on the phone.

New manifest permissions: `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
Removed after step 3: `INTERNET`.

## 4. Radio and engine changes

- **Two queues**: waiting CONTROL bursts go before HELLO and DATA. Running bursts are not
  interrupted.
- **Clean start**: at BeginRun, at DONE and on STOP, remove every waiting DATA burst. At BeginRun
  also set `maxSets` back to `MAX_SETS_START`.
- **Duplicate filter**: one for DATA, cleared at BeginRun as today, and one for HELLO and CONTROL,
  never cleared.
- **`seq` of HELLO and CONTROL** starts at the current Unix time in seconds when the mesh starts and
  goes up by 1 per packet, across runs. After a restart, new packets are then not mistaken for old
  ones. DATA `seq` does not change.
- **`minRssi`** applies to DATA only, so STOP always gets through.
- **Scan refresh**: restart the scan every 4 minutes, also during a run, because Android weakens it
  after 5 minutes (still at most once per 10 s).
- **Clock**: `nowMs()` = wall clock at app start + elapsed time since then, so a network time
  correction cannot jump the clock during a run.

## 5. Packets

The 19-byte header does not change. `runId` 0 means "no run". Payload offsets are as in SPEC §4,
and unused bytes are zero.

### 5.1 HELLO

| Offset | Size | Field |
|---|---|---|
| 0 | 1 | `capabilityFlags` (as today) |
| 1 | 1 | `maxSetsObserved` |
| 2 | 2 | `appVersionCode` |
| 4 | 1 | `phase`: 0 IDLE, 1 JOIN, 2 ARMED, 3 RUNNING, 4 GRACE, 5 DONE |
| 5 | 1 | `batteryPct`, 255 = unknown |
| 6 | 2 | `lastRunId`: highest run this phone knows |
| 8 | 4 | `installId` |
| 12 | 1 | `nameLength`, 0–24 |
| 13 | n | `name`, UTF-8 |

- In IDLE: `runId` 0, every 10 s ± 20 %.
- In JOIN: the run's `runId`, every 2 s, until JOIN's `heardMask` contains this phone.
- In ARMED, RUNNING and GRACE: none, so measurements are not disturbed.

### 5.2 CONTROL subtypes

| Subtype | Name | Sender | Fields after `subtype` |
|---|---|---|---|
| 1 | JOIN | coordinator | 1: `heardMask` u16 |
| 2 | START | coordinator | unchanged (SPEC §4.3) |
| 3 | STOP | coordinator | none |
| 4 | RESULT_REQUEST | coordinator | 1: `missingPage0` u16, 3: `missingPage1` u16 (masks of phones) |
| 5 | RESULT | every phone | section 8 |
| 6 | COLLECT | coordinator | 1: `targetId` u16, 3: `token` u32 |

Masks use bit `(id − 1)`, like `rosterMask`.

## 6. Run flow

1. **Phone list.** The coordinator lists every phone it hears: name, number, battery, version, last
   seen. A phone not heard for 35 s outside a run is *missing*. The human ticks the expected phones.
2. **Checks.** New run is blocked if two `installId`s share a number or an expected phone has another
   app version. A phone that hears a HELLO with its own number and another `installId` also warns.
3. **Run number.** `runId = max(own lastRunId, every lastRunId heard) + 1`, so old logs are not
   overwritten even if the coordinator app was reinstalled.
4. **JOIN** is sent every 2 s. The window closes when every expected phone has answered, or after
   20 s. If phones are missing, the coordinator asks: retry, continue without them, or cancel.
5. **START** is sent every 2 s until `startAtMs`, always with the same `startAtMs`. A phone whose bit
   is in the roster accepts it in JOIN **or IDLE**, unless it already finished or stopped that run.
6. **STOP** can be pressed in any phase. It is sent every 2 s until all roster phones report IDLE, or
   for 30 s. A phone that gets it logs `PHASE` with detail `STOPPED`, closes its log and goes to IDLE.
   A phone that misses it finishes the run by itself.
7. **Run queue.** The coordinator holds a list of configs, each with a repeat count. The next run
   starts when all roster phones report IDLE and results have arrived or timed out. If a phone is
   missing, the queue pauses.

## 7. Clocks without Wi-Fi

**Starting together.** The coordinator's clock is the mesh time. Each phone computes
`delta = localReceiveTime − sentAt` for every JOIN and START of the run and keeps the smallest:
`offsetMs = −min(delta)`. The coordinator's offset is 0. The error is the fastest delivery time,
roughly 0.1 s next to the coordinator and more per hop *(estimate)*. That is enough to start a run.

**Measuring latency.** The analysis computes better offsets from the logs. For phones A and B, using
only DATA received directly (`hops = 0`):

```
dAB = min(receive time on B − sentAt on A)
dBA = min(receive time on A − sentAt on B)
clockB − clockA = (dAB − dBA) / 2        error ≤ (dAB + dBA) / 2
```

Phones that never hear each other are linked through others by the path with the smallest total
`dAB + dBA`, starting at the coordinator. If no path exists, the header offset is used and marked
approximate. The report prints the error bound. SNTP and `INTERNET` are removed.

## 8. Results after each run (through the mesh)

Every phone keeps the result of its last run in memory. After GRACE the coordinator sends
RESULT_REQUEST every 4 s until everything arrived, for at most 60 s. A phone whose bit is set
answers after a random 0–3 s.

RESULT has two pages: page 0 for origins 1–8, page 1 for 9–15. Page 1 is requested only if the
roster has a number above 8.

| Offset | Size | Field |
|---|---|---|
| 0 | 1 | `subtype` = 5 |
| 1 | 1 | `page` |
| 2 | 2 | `sent` |
| 4 | 4 | `relayed` |
| 8 | 4 | `suppressed`, including cancelled |
| 12 | 2 | `maxQueueDepth` |
| 14 | 2 | `advErrors` |
| 16 | 2 | `scanErrors` |
| 18 | 2 | `corrupt` |
| 20 | 14 × 8 | per origin: `received` u16, `minDirectDelta` i32, `p50Delta` i32, `p95Delta` i32 |

A delta is `receive time − sentAt` on the two raw clocks; `0x7FFFFFFF` = no value. The coordinator
corrects them with the method of section 7. It shows total delivery %, the delivery matrix, the
worst pair's p95 and errors. The Python report stays the official result.

## 9. Collect logs (direct connection)

The mesh only carries the request. The file goes over a direct **Bluetooth LE L2CAP channel**: a
plain data stream between two phones. It uses the same kind of connection as GATT, but without
GATT's small reads and writes. It needs Android 10 and no pairing.

```
Coordinator                                   Phone 7
    |--- COLLECT(target 7, token) -- mesh ------>|  opens an L2CAP server
    |<-- offer: number, token, PSM -- direct ----|  connectable advertising, up to 20 s
    |--- connect to that PSM ------------------->|
    |--- LIST ---------------------------------->|
    |<-- file names, sizes, SHA-256 -------------|
    |--- GET each file the coordinator lacks --->|
    |<-- gzip data ------------------------------|
    |    unpack, check SHA-256, save             |
    |--- BYE ----------------------------------->|  back to normal
    then phone 8, 9, ...
```

1. Works only when all phones are IDLE. One phone at a time.
2. COLLECT is repeated every 2 s until the offer is heard. After 20 s without one, the phone is marked
   *out of range* and the coordinator moves on, then retries those phones once at the end.
3. The offer is Service Data UUID `0xFFF1`: `version` u8 = 1, `originId` u16, `token` u32, `psm` u16.
   The scanner gets a second filter for it. Offers are never relayed.
4. Every message on the channel is `kind` u8, `length` u32, body:

| Kind | Name | Body |
|---|---|---|
| 1 | LIST | `token` u32; a wrong token closes the channel |
| 2 | FILES | `count` u16, then per file: `nameLength` u8, name, `size` u32, SHA-256 (32 bytes) |
| 3 | GET | file name |
| 4 | FILE | the whole file, gzip |
| 5 | ERROR | reason, UTF-8 |
| 6 | BYE | empty |

5. The coordinator accepts only names of the form `run_NNNN_phone_NN.csv` with that phone's number,
   and at most 64 MB unpacked. It writes to a `.part` file and renames it after the SHA-256 matches.
6. No data for 10 s closes the channel. A broken file is fetched again from its beginning; finished
   files are skipped.
7. Phones **never delete** logs because of a collection.
8. Files are saved as `collected/run_NNNN/run_NNNN_phone_NN.csv`, together with the coordinator's own
   log. *Share* creates one ZIP with those folders, ready for `analyze_run.py`.

The screen shows one line per phone: waiting, connecting, 3 of 8 files, done, or out of range.

### Why not Wi-Fi Direct first

Wi-Fi Direct is much faster, but Wi-Fi must be on at every phone, and since Android 10 an app cannot
turn it on. It also needs another permission and may show a confirmation on the other phone. That
breaks the "never touch the phones" goal.

It stays the fallback. The messages above work on any stream, so only the connection part would
change. **Decision test** (step 0): two phones, 1 MB, 1 m and 5 m apart, 10 transfers each.

- Average of 40 KB/s or more and at least 9 of 10 succeed at 1 m: use L2CAP.
- Otherwise: the humans choose between slower collection and Wi-Fi Direct.

At 40 KB/s, 15 phones with 0.7 MB compressed each take about 5 minutes *(estimate)*.

## 10. Log format

`meta.formatVersion` becomes 2. New header line `meta.name` after `meta.originId`.
`meta.clockOffsetMs` now means the offset to the coordinator's clock. New `PHASE` detail `STOPPED`.
The analysis reads versions 1 and 2, and marks stopped runs.

## 11. Limits we accept

- No authentication: anyone with the app could send STOP or request logs. `token` only prevents
  mix-ups. Encryption stays out of scope.
- All phones must run the same build, because HELLO, JOIN and `seq` change.
- Full logs need direct range. Results do not.

## 12. Steps

One PR per row where possible; every step is tested on 3 phones before the next.

| Step | Content | Area | Done when |
|---|---|---|---|
| 0 | L2CAP speed test in a throwaway app, not merged | — | The decision test has numbers |
| 1 | Sections 4 and 6.3–6.5: reliable runs | `contract`, `packet`, `engine`, `radio`, `run` | 20 runs in a row, all phones, no mesh restart |
| 2 | Sections 3, 5.1, 6.1–6.2 and 6.6–6.7: names, list, STOP, queue | `contract`, `packet`, `service`, `run`, `ui` | A queue of 5 runs without touching the other phones |
| 3 | Sections 7 and 10: clocks | `contract`, `run`, `metrics`, `tools` | Full report with airplane mode on and Bluetooth on |
| 4 | Section 8: results | `packet`, `run`, `metrics`, `ui` | Coordinator delivery % equals the Python report |
| 5 | Section 9: collect logs | `radio`, new `transfer/`, `ui`, `tools` | All files collected with matching SHA-256 |

Steps 1 and 2 share the packet changes; step 1 brings `heardMask` and the new `seq` rule, step 2 the
rest of HELLO.

## 13. Decisions needed from both humans

1. Approve this design as a change to the SPEC and architecture.
2. Allow a direct Bluetooth connection for log collection only. GATT is out of scope today.
3. Allow claude to work in gemini's area (`run/`, `metrics/`, `ui/`, `tools/`) for these steps.
4. Owner of the new `transfer/` package. Proposal: claude.
