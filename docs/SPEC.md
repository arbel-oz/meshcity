# MeshCity PoC — SPEC

This is the exact contract both agents implement. Byte offsets, names, units and algorithms here
are binding. If something is missing or unclear, open a `question` issue (see `AGENTS.md`).

All multi-byte integers are **big-endian, unsigned** unless marked signed. Times are milliseconds.

## 1. Constants

`[P]` = per-run parameter sent in CONTROL START (section 4.3). Others are compile-time constants
in `contract/Constants.kt`.

| Name | Value | Notes |
|---|---|---|
| `SERVICE_UUID_16` | `0xFFF0` | Full UUID `0000FFF0-0000-1000-8000-00805F9B34FB` |
| `HEADER_SIZE` | 19 bytes | |
| `MAX_PACKET_SIZE` | 220 bytes | |
| `MIN_PACKET_SIZE` | 24 bytes | |
| `packetSize` `[P]` | 220 | DATA only; range 24–220. HELLO and CONTROL are always 220 |
| `ADV_INTERVAL_UNITS` | 160 | 160 × 0.625 ms = 100 ms (Android minimum) |
| `burstMs` `[P]` | 2000 | Range 100–10000; sent to Android as `duration = burstMs / 10` |
| `MAX_SETS_START` | 4 | Concurrent advertising sets; lowered automatically (section 6.2) |
| `secondaryPhy` `[P]` | `2M` | `1M`, `2M` or `CODED` |
| `txPower` `[P]` | `HIGH` | `ULTRA_LOW`, `LOW`, `MEDIUM`, `HIGH` |
| `ttl` `[P]` | 7 | Initial TTL of DATA |
| `CONTROL_TTL` | 7 | TTL of HELLO, CONTROL and CHAT, always |
| `k` `[P]` | 2 | Suppression threshold; range 1–4 (section 5.3) |
| `backoffMinMs` `[P]` | 20 | Delay at `RSSI_WEAK` |
| `backoffMaxMs` `[P]` | 300 | Delay at `RSSI_STRONG` |
| `RSSI_WEAK` | −100 dBm | |
| `RSSI_STRONG` | −40 dBm | |
| `jitterMaxMs` `[P]` | 50 | Uniform extra delay 0..jitterMaxMs |
| `minRssi` `[P]` | −127 | −127 = filter off |
| `rateMilliPerSec` `[P]` | 500 | 500 = 0.5 messages per second per phone |
| `rateJitterPct` `[P]` | 20 | ±20 % on each send interval |
| `messageCount` `[P]` | 100 | DATA messages each phone sends |
| `graceSec` `[P]` | 30 | Wait after the last send before the run closes |
| `resendMax` `[P]` | 0 | Resends of an own DATA message that nobody repeated; range 0-3, 0 = off (section 5.6) |
| `gpsLog` `[P]` | 0 | 1 = log this phone's position during the run, 0 = off (section 7.7) |
| `RESEND_MARGIN_MS` | 300 | Section 5.6 |
| `RESEND_MAX_WAIT_MS` | 10000 | Section 5.6 |
| `RESEND_MAX_QUEUE` | 8 | Section 5.6 |
| `LOCATION_INTERVAL_SEC` | 10 | Section 7.7 |
| `JOIN_WINDOW_SEC` | 20 | JOIN length when no phone was heard before the run |
| `JOIN_MIN_SEC` | 6 | Shortest JOIN |
| `JOIN_TIMEOUT_SEC` | 30 | A participant leaves JOIN after this long without a JOIN |
| `CONTROL_REPEAT_SEC` | 2 | Interval of repeated JOIN, START and STOP |
| `STOP_REPEATS` | 10 | |
| `RESULT_REQUEST_SEC` | 4 | Section 7.5 |
| `RESULT_TIMEOUT_SEC` | 90 | Section 7.5 |
| `RESULT_REPLY_MAX_MS` | 3000 | Section 7.5 |
| `RESULT_RESEND_SEC` | 8 | Section 7.5 |
| `RUN_GAP_SEC` | 5 | Pause between two runs of a queue |
| `PRESENCE_INTERVAL_SEC` | 10 | HELLO interval in IDLE, ± `PRESENCE_JITTER_PCT` (20) % |
| `PHONE_MISSING_SEC` | 35 | |
| `MAX_NAME_BYTES` | 24 | UTF-8 |
| `MAX_CHAT_BYTES` | 175 | UTF-8; section 4.5 |
| `HELLO_INTERVAL_SEC` | 2 | |
| `START_DELAY_SEC` | 15 | `startAt = now + 15 s` |
| `DEDUP_CAPACITY` | 65 536 | Entries per filter; the DATA filter is cleared at every new run |
| `STATS_INTERVAL_MS` | 1000 | |
| `SNTP_HOST` | `time.google.com` | UDP 123 |
| `MAX_ORIGIN_ID` | 15 | `originId` is 1–15; 0 is invalid |

## 2. On-air wrapper

Each packet is sent as one Extended Advertising PDU:

- `AdvertiseData` containing exactly one Service Data field: UUID `SERVICE_UUID_16`, data = the
  packet bytes. No device name, no TX power, no other fields.
- AD bytes on air: 1 (length) + 1 (type `0x16`) + 2 (UUID) + packet = 224 bytes at 220.
- The scanner matches on Service Data UUID `0xFFF0` and passes `serviceData[0xFFF0]` to the
  decoder.

## 3. Packet header (19 bytes)

| Offset | Size | Field | Type | Rules |
|---|---|---|---|---|
| 0 | 1 | `type` | u8 | 1 = DATA, 2 = HELLO, 3 = CONTROL, 4 = CHAT; anything else is CORRUPT |
| 1 | 2 | `runId` | u16 | Run this packet belongs to; 0 = no run (HELLO in IDLE, CHAT) |
| 3 | 2 | `originId` | u16 | Phone that created the packet, 1–15 |
| 5 | 4 | `seq` | u32 | DATA: per origin and run, starting at 1. HELLO, CONTROL and CHAT: per origin and type, starting at the Unix time in seconds when the mesh starts, +1 per packet across runs |
| 9 | 2 | `lastHopId` | u16 | Phone that transmitted this copy. Origin sets it to `originId` |
| 11 | 1 | `ttl` | u8 | Remaining relays allowed |
| 12 | 1 | `hops` | u8 | Relays done so far. Origin sets 0 |
| 13 | 6 | `sentAt` | u48 | Origin's local wall clock (section 7.3) at creation; relays never change it |
| 19 | n | `payload` | bytes | Depends on `type` (section 4) |

Relays change only `lastHopId`, `ttl` and `hops`.

The dedup key of a packet is `(type, runId, originId, seq)` (issue #3: `seq` restarts every run,
so without `runId` a new run's JOIN or START could look like a duplicate).

## 4. Payloads

Payload offsets below are relative to the start of the payload (packet byte 19).

### 4.1 DATA

`payload` length = `packetSize − 19`. Byte `i` (0-based) is:

```
p[i] = (originId * 131 + seq * 31 + i * 7) mod 256
```

Computed with 64-bit arithmetic. The receiver recomputes it; any mismatch makes the packet
CORRUPT. A DATA packet whose total length is not the current run's `packetSize` is CORRUPT.

### 4.2 HELLO (total packet size always 220)

| Offset | Size | Field | Type |
|---|---|---|---|
| 0 | 1 | `capabilityFlags` | u8: bit0 extended advertising, bit1 LE 2M PHY, bit2 LE Coded PHY |
| 1 | 1 | `maxSetsObserved` | u8, 0 = not known yet |
| 2 | 2 | `appVersionCode` | u16 |
| 4 | 1 | `phase` | u8: 0 IDLE, 1 JOIN, 2 ARMED, 3 RUNNING, 4 GRACE, 5 DONE |
| 5 | 1 | `batteryPct` | u8, 255 = unknown |
| 6 | 2 | `lastRunId` | u16, highest run this phone knows |
| 8 | 4 | `installId` | u32, random per installation |
| 12 | 1 | `nameLength` | u8, 0–24 |
| 13 | n | `name` | UTF-8 |
| 13 + n | rest | zero | |

HELLO `runId` = the run being joined, or 0 in IDLE.

### 4.3 CONTROL (total packet size always 220)

Offset 0 is `subtype`: 1 = JOIN, 2 = START, 3 = STOP, 4 = RESULT_REQUEST, 5 = RESULT. Unknown subtype is CORRUPT. Unused bytes are zero.

**JOIN** (subtype 1): opens a run. Offset 1: `heardMask` u16, the phones whose HELLO arrived (bit
`(id − 1)`). Offset 3: `stoppedRunId` u16, the last run the coordinator stopped, 0 = none.

**STOP** (subtype 3): no fields. Stops the run in the header's `runId`.

**RESULT_REQUEST** (subtype 4): offsets 1 and 3: `missingPage0`, `missingPage1` u16, the phones whose
page is still missing (bit `(id − 1)`).

**RESULT** (subtype 5), sent by every phone; page 0 = origins 1–8, page 1 = origins 9–15:

| Offset | Size | Field | Type |
|---|---|---|---|
| 0 | 1 | `subtype` = 5 | u8 |
| 1 | 1 | `page` | u8, 0 or 1 |
| 2 | 2 | `sent` | u16 |
| 4 | 4 | `relayed` | u32, without cancelled relays |
| 8 | 4 | `suppressed` | u32, with cancelled relays |
| 12 | 2 | `maxQueueDepth` | u16 |
| 14 | 2 | `advErrors` | u16 |
| 16 | 2 | `scanErrors` | u16 |
| 18 | 2 | `corrupt` | u16 |
| 20 | 14 × 8 | per origin: `received` u16, `minDirectDelta`, `p50Delta`, `p95Delta` | i32, `0x7FFFFFFF` = none |

A delta is `receive time − sentAt` in ms on two different clocks; `minDirectDelta` uses only packets
with `hops = 0`. Percentiles are nearest rank. After the 8 origins, in both pages:

| Offset | Size | Field | Type |
|---|---|---|---|
| 132 | 2 | `resent` | u16 |
| 134 | 4 | `latE7` | i32, degrees × 10⁷ |
| 138 | 4 | `lonE7` | i32, degrees × 10⁷ |
| 142 | 2 | `accuracyM` | u16, metres; 65535 = no position |

**START** (subtype 2):

| Offset | Size | Field | Type |
|---|---|---|---|
| 0 | 1 | `subtype` = 2 | u8 |
| 1 | 6 | `startAtMs` | u48, on the coordinator's clock (section 7.3) |
| 7 | 2 | `burstMs` | u16 |
| 9 | 1 | `secondaryPhy` | u8: 1 = 1M, 2 = 2M, 3 = CODED |
| 10 | 1 | `txPower` | u8: 0 ULTRA_LOW, 1 LOW, 2 MEDIUM, 3 HIGH |
| 11 | 1 | `ttl` | u8 |
| 12 | 1 | `k` | u8 |
| 13 | 2 | `backoffMinMs` | u16 |
| 15 | 2 | `backoffMaxMs` | u16 |
| 17 | 1 | `jitterMaxMs` | u8 |
| 18 | 1 | `minRssi` | **i8 (signed)** |
| 19 | 2 | `rateMilliPerSec` | u16 |
| 21 | 1 | `rateJitterPct` | u8 |
| 22 | 2 | `messageCount` | u16 |
| 24 | 1 | `graceSec` | u8 |
| 25 | 1 | `packetSize` | u8 |
| 26 | 2 | `rosterMask` | u16: bit `(id − 1)` set = phone `id` takes part |
| 28 | 1 | `resendMax` | u8 |
| 29 | 1 | `gpsLog` | u8 |

### 4.4 Test vectors (hex)

DATA, `runId=1`, `originId=3`, `seq=42`, `lastHopId=3`, `ttl=7`, `hops=0`,
`sentAt=1764441600000`, `packetSize=24`:

```
01 00 01 00 03 00 00 00 2a 00 03 07 00 01 9a d0 ea 30 00 9f a6 ad b4 bb
```

The same packet after one relay by phone 5:

```
01 00 01 00 03 00 00 00 2a 00 05 06 01 01 9a d0 ea 30 00 9f a6 ad b4 bb
```

CONTROL START from phone 1, `runId=1`, `seq=1`, `sentAt=1764441600000`,
`startAtMs=1764441615000`, all defaults from section 1, roster = phones 1, 2, 3. First 48 bytes
(the remaining 172 bytes are zero):

```
03 00 01 00 01 00 00 00 01 00 01 07 00 01 9a d0 ea 30 00 02 01 9a d0 ea 6a 98 07 d0 02 03 07 02
00 14 01 2c 32 81 01 f4 14 00 64 1e dc 00 07 00
```

These vectors are unit tests in `test/packet/`.

### 4.5 CHAT (total packet size 24-220)

| Offset | Size | Field | Type |
|---|---|---|---|
| 0 | 1 | `nameLength` | u8, 0-24 |
| 1 | n | `name` | UTF-8 |
| 1 + n | 1 | `textLength` | u8, 1-175 |
| 2 + n | m | `text` | UTF-8 |

Zero padding up to the 24-byte minimum. A wrong length or a blank text is CORRUPT. Control characters
and direction overrides are replaced by spaces on both sides. CHAT is not encrypted.

## 5. Engine: receive and relay

The engine runs as **one event loop** (a single coroutine reading a `Channel`). Radio callbacks,
timers and API calls only post events to the channel. No locks.

### 5.1 On every received advertisement `(bytes, rssiDbm, atMs)`

1. **Decode.** On failure → log `CORRUPT` (detail = reason), stop.
2. **Own packet.** If `originId == myId` → stop, no log, except that a repeat of our DATA may
   cancel its resend (section 5.6). A HELLO is still handed to the run
   controller, which finds a second phone with this number by its `installId`.
3. **RSSI gate.** DATA only. If `rssiDbm < minRssi` → log `DROPPED_RSSI`, stop.
4. **Run gate.** DATA whose `runId` is not the current run (phase ARMED, RUNNING or GRACE;
   ARMED is included because clocks differ by a few hundred ms) → log
   `DROPPED_RUN`, stop. HELLO, CONTROL and CHAT pass this gate in any phase.
5. **Dedup.** One filter for DATA, one for HELLO, CONTROL and CHAT. If the key was seen → log `DUPLICATE`. If a relay for this key is pending
   or queued (section 5.4) and `lastHopId != myId`, add `lastHopId` to its `heardFrom` set. Stop.
6. **New packet.** Remember the key. Log `RECEIVED`. If HELLO or CONTROL, hand it to the run
   controller; if CHAT, to the chat room.
7. **TTL gate.** If `ttl == 0` → log `DROPPED_TTL`, stop.
8. **Schedule relay** (section 5.2) with `heardFrom = { lastHopId }`.

### 5.2 Relay delay

```
r      = clamp(rssiDbm, RSSI_WEAK, RSSI_STRONG)
frac   = (r − RSSI_WEAK) / (RSSI_STRONG − RSSI_WEAK)        // 0.0 weak … 1.0 strong
delay  = backoffMinMs + frac * (backoffMaxMs − backoffMinMs) + uniform(0, jitterMaxMs)
```

A weak signal means the sender is far away, so this phone waits less and relays first.
For HELLO, CONTROL and CHAT use the defaults from section 1, not the run's values.

### 5.3 When the relay timer fires

- If `heardFrom.size − 1 >= k` (that is, at least `k` **other** distinct phones were heard
  relaying it after the first reception) → log `SUPPRESSED` (detail = `heard=<size>`).
- Otherwise build the relay copy: `ttl − 1`, `hops + 1`, `lastHopId = myId`, all other bytes
  unchanged → enqueue in the burst queue → log `RELAYED`. The relay is now **queued**
  (section 5.4) and keeps its `heardFrom` set.

### 5.4 While a relay waits in the queue

Under load a relay can wait in the burst queue (section 6.2) for seconds, while other phones
relay the same key. The `k` rule therefore applies again while it waits:

- When a duplicate makes `heardFrom.size − 1 >= k` for a queued relay, ask the radio to remove
  its burst (`cancel`, section 6.2), once per relay.
- If the radio removed it (the burst had not started) → log `RELAY_CANCELLED` (packet fields of
  the copy, queueDepth, detail = `heard=<size>`). If it had already started, nothing is logged.
- The engine cannot see when a burst starts, so a relay stays tracked until the radio's answer
  or the next run start or end (BeginRun, EndRun), which drops all pending and queued DATA relays. An answer that arrives after
  BeginRun is ignored (not logged).

### 5.5 Chat

- CHAT is sent and relayed like HELLO: `runId` 0, TTL `CONTROL_TTL`, default radio parameters, no
  RSSI gate and no run gate.
- So that chat adds no load to a measurement, a participant cannot send CHAT from JOIN to the end of
  the run, and the coordinator cannot until its queue ends. A phone left out of the run cannot send
  from START until STOP or the planned end (`startAt` + `messageCount` / rate + `graceSec`). A phone
  that heard neither JOIN nor START cannot know about the run.
- The chat text is never written to the CSV. A text that is blank after cleaning is not sent.
- Hearing our own CHAT with another `lastHopId` proves that phone received it. A phone whose relay
  was suppressed is not counted, so the number shown is a minimum.
- The chat room also shows DATA while a run is on. DATA carries no text, so the screen shows a fixed
  phrase chosen from `(originId, seq)`, always labelled `test #<seq>`.

### 5.6 Resend

Only for own DATA, and only if `resendMax > 0` and `ttl > 0`. A phone that hears nobody repeat its
message sends it again. The wait follows the current latency, because a fixed wait would add traffic
exactly when the network is busy.

- **Repeat heard.** An own DATA packet of the current run with `lastHopId != myId` that passes the
  RSSI gate. The first one for a `seq` ends its wait → log `REPEAT_HEARD`.
- **Start of the wait.** When the message's own burst starts (`BURST_START`), not when it is queued.
- **Length of the wait**, as in RFC 6298. The sample `R` is the time from the burst start to the first
  repeat, for messages that were not resent (Karn's rule):

```
first sample:  average = R;  deviation = R / 2
later samples: deviation = 3/4 deviation + 1/4 |average − R|;  average = 7/8 average + 1/8 R
wait = clamp(average + 4 * deviation, burstMs + RESEND_MARGIN_MS, RESEND_MAX_WAIT_MS)
```

  Before the first sample: `2 * burstMs + 1000` with the same clamp. The lower limit wins if it is
  above the upper one. Every resend doubles the next waits, up to `RESEND_MAX_WAIT_MS`, until the next
  sample.
- **End of the wait without a repeat.** If `queueDepth >= RESEND_MAX_QUEUE` → log `RESEND_SKIPPED` and
  wait again. Otherwise enqueue the same packet again (same key, `sentAt`, payload and `ttl`,
  `hops = 0`) → log `RESENT`; the next wait starts with its burst. Both count as an attempt; after
  `resendMax` attempts the phone gives up.
- Phones that already have the message drop the copy as `DUPLICATE` and do not relay it again.
- A repeat that arrives while the resend is waiting in the burst queue does not remove it.
- A burst that fails to start (`ADV_ERROR`) starts no wait, so its message is not sent again.
- BeginRun and EndRun drop all waits and samples.

## 6. Radio

### 6.1 Burst

One burst = one `AdvertisingSet` started with `BluetoothLeAdvertiser.startAdvertisingSet`:

| Setting | Value |
|---|---|
| `setLegacyMode` | false |
| `setConnectable` / `setScannable` | false / false |
| `setInterval` | `ADV_INTERVAL_UNITS` (160) |
| `setTxPowerLevel` | from `txPower` |
| `setPrimaryPhy` | `PHY_LE_CODED` if `secondaryPhy == CODED`, else `PHY_LE_1M` |
| `setSecondaryPhy` | from `secondaryPhy` |
| `duration` | `burstMs / 10` (units of 10 ms) |
| `maxExtendedAdvertisingEvents` | 0 |

`onAdvertisingSetStarted(SUCCESS)` → log `BURST_START` and report the tag to the engine (section 5.6). When the duration ends, Android only
disables the set (`onAdvertisingEnabled(set, false, …)`) and the set keeps its controller slot, so
the radio then calls `stopAdvertisingSet` → `onAdvertisingSetStopped` → log `BURST_END` → start the
next queued burst (issue #6). Safety net: if a burst has not ended `burstMs + 1000` ms after it was
requested, the radio stops it (or reports a start failure if it never started).

### 6.2 Burst queue

- Waiting CONTROL bursts go first; own DATA, relays, HELLO and CHAT share one FIFO behind them.
- At BeginRun and EndRun every waiting DATA burst is removed. BeginRun also sets `maxSets` back to
  `MAX_SETS_START`. Bursts removed this way are not logged.
- Up to `maxSets` bursts run at the same time; `maxSets` starts at `MAX_SETS_START`.
- If a start fails with `ADVERTISE_FAILED_TOO_MANY_ADVERTISERS`: set
  `maxSets = max(1, currentlyActive)`, put the item back at the head of the queue, log
  `ADV_ERROR` (detail = `too_many maxSets=<n>`).
- Any other start failure: log `ADV_ERROR` (detail = the error code), drop the item.
- `queueDepth` = number of items waiting, not counting running bursts.
- `cancel(tag)` removes the waiting item with that tag and answers `true`; if the item is not
  waiting (already started, ended or never queued) it answers `false`. Running bursts are never
  stopped early. The answer is posted back to the engine's loop (section 5). The tag has no
  `runId`, so a burst of an earlier run still waiting with the same tag could be removed instead;
  runs are minutes apart, so this is accepted in the PoC.

### 6.3 Scanner

- Started when the service starts and restarted every 4 minutes, because Android may weaken long
  scans; never restarted more than once per 10 s (Android allows 5 starts per 30 s).
- `ScanFilter`: Service Data UUID `0xFFF0`.
- `ScanSettings`: `SCAN_MODE_LOW_LATENCY`, `setLegacy(false)`, `setPhy(PHY_LE_ALL_SUPPORTED)`,
  `CALLBACK_TYPE_ALL_MATCHES`, report delay 0.
- `onScanFailed` → log `SCAN_ERROR` (detail = error code).

### 6.4 Capabilities (checked at start-up, shown in Setup, sent in HELLO)

`isLeExtendedAdvertisingSupported`, `isLe2MPhySupported`, `isLeCodedPhySupported`,
`leMaximumAdvertisingDataLength`. A phone without extended advertising cannot take part; Setup
shows a red warning.

## 7. Run lifecycle

### 7.1 Phases

`IDLE → JOIN → ARMED → RUNNING → GRACE → DONE → IDLE`

| Phase | Coordinator | Participant |
|---|---|---|
| IDLE | Starts a queue of runs (section 7.4). `runId` = highest run known to any phone + 1 | Sends HELLO with `runId` 0 every `PRESENCE_INTERVAL_SEC` |
| JOIN | Repeats JOIN and collects HELLOs with this `runId` until every expected phone answered (at least `JOIN_MIN_SEC`) or the human skips the missing ones; then START with `rosterMask` = itself + the expected phones that answered | Sends HELLO every `HELLO_INTERVAL_SEC` until its bit is in `heardMask` |
| ARMED | Repeats START until `startAtMs` | On START, in JOIN or IDLE: if its bit is not in `rosterMask` → back to IDLE; else open the log file and wait for `startAtMs` |
| RUNNING | Sends DATA | Sends DATA |
| GRACE | `graceSec` after own last DATA | same |
| DONE | Close log | Close log |

One phone is the coordinator (switch in the Run screen, stored on the phone). Only one coordinator per test.
Every phase change is logged as `PHASE` (detail = new phase).
At `ARMED` the engine clears its dedup set and switches to the run's parameters. At `DONE` the
engine goes back to the defaults.

If START arrives after `startAtMs`, start immediately and log `PHASE` with detail
`RUNNING late=<ms>`.

A phone ignores JOIN and START of a run it already finished or stopped.

### 7.2 Traffic

From `startAtMs`, send `messageCount` DATA packets, `seq = 1 … messageCount`. Interval before
each send: `1000000 / rateMilliPerSec` ms × `uniform(1 − j, 1 + j)` with
`j = rateJitterPct / 100`. Log `SENT` when the packet is created and enqueued.

### 7.3 Clock sync

Every time in this SPEC comes from one local clock: the wall clock when the app starts plus the time
elapsed since then. It does not follow later corrections of the wall clock.

Start time, without internet:

- `startAtMs` is on the coordinator's clock.
- For every JOIN and START of the run a participant computes `receive time − sentAt` and keeps the
  smallest value `d`; `localStart = startAtMs + d`.

Log header, only for latency in the analysis; runs do not depend on it:

- At JOIN, send 3 SNTP requests to `SNTP_HOST` (2 s timeout each); keep the sample with the
  smallest round-trip.
- `offsetMs = ((t1 − t0) + (t2 − t3)) / 2` (standard SNTP), so `corrected = local + offsetMs`.
- If all requests fail, `offsetMs` is unknown (`null`).

### 7.4 One-phone control

- **Phone list.** The coordinator lists every phone it hears. A new phone is *expected* until the
  human unticks it. Outside a run, a phone not heard for `PHONE_MISSING_SEC` is shown as missing.
- **Start is blocked** while an expected phone has another `appVersionCode` or two phones with
  different `installId` use one number. Such a phone heard for the first time during JOIN is not
  added to the roster; the queue waits for it like for a missing phone.
- **Queue.** The coordinator runs a list of parameter sets one after the other, `RUN_GAP_SEC` apart.
  A missing expected phone holds the queue in JOIN.
- **Stop.** STOP is sent `STOP_REPEATS` times and the rest of the queue is dropped. A participant in
  that run logs `PHASE` with detail `STOPPED`, closes its log and goes to IDLE. JOIN's
  `stoppedRunId` does the same for phones that missed STOP. If the coordinator app or its Bluetooth
  restarts during a run, it sends STOP for that run when it is back.
- **Unattended phones.** The mesh starts by itself when the app opens and after a reboot, unless the
  human stopped it. The service waits while Bluetooth is off and holds a partial wake lock.

### 7.5 Results on the coordinator

- After its own GRACE the coordinator sends RESULT_REQUEST every 4 s until every page arrived, for at
  most 90 s. A phone answers after a random 0–3 s and sends the same page at most every 8 s. Page 1
  is requested only if the roster has an id above 8.
- Clock difference of two phones that hear each other: `(minDelta(A→B) − minDelta(B→A)) / 2`. Other
  phones are linked through the path with the smallest sum of `minDelta(A→B) + minDelta(B→A)`.
  Latency = delta − clock difference; empty if no path exists.
- Delivery % = received / sent over all pairs whose receiver's result arrived. A sender without a
  result counts with `messageCount`. Phones without a result are listed.
- `worstP95Ms` = the highest p95 of any pair; the p95 over all deliveries is never above it.

- A delta that does not fit i32 (clocks weeks apart) is sent as none; the packet still counts as
  received.

### 7.6 Control from a computer

The coordinator accepts adb broadcasts to `.service.AdbReceiver` (sender needs the `DUMP` permission,
which adb has). String extras: `cmd` = `status`, `start` (with `run` = `default` or
`name=value,…` using the `[P]` names), `skip`, `stop`, `include` / `exclude` (with `phone`). The
answer is the broadcast's result data. `tools/run_batch.sh` runs a list of experiments this way.

### 7.7 Position log

Only if `gpsLog = 1`, from ARMED to the end of the run. It never delays or stops a run.

- Source: Android's `LocationManager`, high accuracy, every `LOCATION_INTERVAL_SEC`. Fixes that were
  older than that when they arrived are ignored.
- Every `LOCATION_INTERVAL_SEC` the phone logs `LOCATION` with its newest fix, or the reason why it has
  none: `no_permission`, `location_off`, `open_app` or `no_fix`.
- `open_app`: after a reboot Android gives no position to an app that started in the background, until
  the app was opened once.
- RESULT carries the run's most accurate fix. The coordinator computes the distance of two phones with
  the haversine formula. Indoors the error can be larger than the distance.
- Location is optional: the mesh works without the permission.

## 8. Log file (CSV)

- Path: `getExternalFilesDir(null)/runs/run_<runId 4 digits>_phone_<originId 2 digits>.csv`, e.g.
  `run_0007_phone_03.csv`. Reachable with `adb pull` without root.
- Opened at ARMED, closed at DONE. UTF-8, `\n` line endings.

### 8.1 Header lines

First lines start with `# ` and are `key=value`, in this order:

```
# meta.formatVersion=1
# meta.appVersionCode=<int>
# meta.runId=<int>
# meta.originId=<int>
# meta.coordinator=<true|false>
# meta.model=<Build.MANUFACTURER Build.MODEL>
# meta.androidSdk=<int>
# meta.clockOffsetMs=<int|null>
# meta.caps.extAdv=<bool>
# meta.caps.phy2m=<bool>
# meta.caps.phyCoded=<bool>
# meta.caps.maxAdvDataLength=<int>
# config.startAtMs=<int, coordinator clock>
# config.burstMs=<int>
# config.secondaryPhy=<1M|2M|CODED>
# config.txPower=<ULTRA_LOW|LOW|MEDIUM|HIGH>
# config.ttl=<int>
# config.k=<int>
# config.backoffMinMs=<int>
# config.backoffMaxMs=<int>
# config.jitterMaxMs=<int>
# config.minRssi=<int>
# config.rateMilliPerSec=<int>
# config.rateJitterPct=<int>
# config.messageCount=<int>
# config.graceSec=<int>
# config.packetSize=<int>
# config.resendMax=<int>
# config.gpsLog=<0|1>
# roster=<comma-separated originIds, ascending>
```

### 8.2 Columns

```
localTsMs,event,type,originId,seq,lastHopId,ttl,hops,rssi,sentAt,queueDepth,detail
```

Empty when not applicable. `type` is `DATA|HELLO|CONTROL|CHAT`. `detail` has no commas; multiple
values are `key=value;key=value`.

### 8.3 Events

| Event | When | Fields set |
|---|---|---|
| `SENT` | Own DATA created and enqueued | packet fields, queueDepth |
| `RECEIVED` | First reception of a key | packet fields, rssi |
| `DUPLICATE` | Later receptions | packet fields, rssi |
| `RELAYED` | Relay copy enqueued | packet fields of the copy, queueDepth |
| `SUPPRESSED` | Relay cancelled by k when its timer fires | packet fields, detail `heard=<n>` |
| `RELAY_CANCELLED` | Queued relay removed by k before its burst started (section 5.4) | packet fields of the copy, queueDepth, detail `heard=<n>` |
| `DROPPED_TTL` / `DROPPED_RSSI` / `DROPPED_RUN` | Section 5.1 | packet fields, rssi |
| `CORRUPT` | Decode failed | detail = reason, rssi |
| `BURST_START` / `BURST_END` | Section 6.1 | type, originId, seq, queueDepth |
| `ADV_ERROR` / `SCAN_ERROR` | Sections 6.2 / 6.3 | detail |
| `STATS` | Every `STATS_INTERVAL_MS` | queueDepth, detail `active=<n>;maxSets=<n>` |
| `PHASE` | Section 7.1 | detail = phase, or `STOPPED` (section 7.4) |
| `REPEAT_HEARD` | First repeat of an own message (section 5.6) | packet fields of the repeat, rssi, detail `delayMs=<n>` |
| `RESENT` | Own message enqueued again | packet fields, queueDepth, detail `attempt=<n>;waitMs=<n>` |
| `RESEND_SKIPPED` | Resend left out because of a long queue | packet fields, detail `queue=<n>` |
| `LOCATION` | Section 7.7 | detail `lat=<deg>;lon=<deg>;accM=<n>;ageMs=<n>` or `unavailable=<reason>` |

Sample files: `docs/samples/run_0001/`.

### 8.4 Result file (coordinator only)

`getExternalFilesDir(null)/results/run_<runId 4 digits>.csv`: lines `# key=value` with the summary of
section 7.5, the parameters and one `phone.<id>` line per phone (with `resent` and its position), then
one row per pair: `originId,receiverId,sent,received,p50LatencyMs,p95LatencyMs,distanceM`.

## 9. Analysis (`tools/analysis`)

Input: one folder per run with every phone's CSV (`tools/collect_logs.sh` creates it).

Definitions:

- **Expected pairs**: for every `SENT` DATA `(originId, seq)` and every phone `r` in `roster`,
  `r != originId`.
- **Delivered pair**: phone `r`'s file has a `RECEIVED` row with the same `originId, seq`.
- **Delivery %** = delivered pairs / expected pairs × 100.
- **Failure matrix**: origin × receiver, percent delivered.
- **Latency** of a delivered pair = `(recv.localTsMs + offset_r) − (sentAt + offset_origin)`;
  missing if either offset is `null` (count those separately).
- **Transmissions per message** = 1 + number of `RELAYED` and `RESENT` rows minus number of
  `RELAY_CANCELLED` rows for that `(originId, seq)` across all files.
- **Suppression %** = (`SUPPRESSED` + `RELAY_CANCELLED`) / (`SUPPRESSED` + `RELAYED`).
- **Path** of a delivery = the `lastHopId` of its `RECEIVED` row, plus `hops`.

`analyze_run.py <runFolder>` writes `report.html` (plotly, self-contained) and `summary.csv` with
columns:

```
runId,devices,rateMilliPerSec,burstMs,secondaryPhy,txPower,ttl,k,packetSize,sent,
expectedPairs,deliveredPairs,deliveryPct,latencyP50Ms,latencyP95Ms,latencyMaxMs,
txPerMessage,suppressionPct,maxQueueDepth,corrupt,advErrors,scanErrors
```

`analyze_sweep.py <folder of runs>` reads every `summary.csv` and plots delivery % and p95
latency against total load (`devices × rate`), `burstMs`, `k` and `secondaryPhy`. Threshold
lines: delivery 99 % and p95 latency `--p95-limit-ms` (default 10000, set by the humans).
