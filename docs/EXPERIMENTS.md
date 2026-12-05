# MeshCity — Field experiment plan

About four weeks of park evenings and home weekends to find the limits of the PoC app: how many phones, how much
load, how far, and which parameters (burst, K, PHY, TTL, packet size) work best. The plan ends
with a proof run: 15 phones, 2-D layout, high load, at least 99% delivery.

All metrics come from `tools/analysis` (`analyze_run.py`, `analyze_sweep.py`); their exact
definitions are in `docs/SPEC.md` §9. This file only plans the runs and says how to read them.

## 1. Questions and definitions

| Stage | Question |
|---|---|
| 0 | Does the whole pipeline work, from JOIN to the report? |
| 1 | How far does one hop reach, per PHY and TX power? (R99, R50) |
| 2 | What total load can the air carry when every phone hears every other? |
| 3 | Which burst, K, PHY and packet size give the highest capacity? |
| 4 | How far does a multi-hop line reach, and what is the smallest TTL that gets there? |
| 5 | What is the capacity of a 2-D grid, where messages take several hops? |
| 6 | Does the mesh keep working while some phones move? |
| 7 | How long does a phone last on battery, and does any brand kill the service? |
| 8 | Proof run: 15 phones, 2-D, high load, ≥ 99% delivery. |

- **Success** for a run: deliveryPct ≥ 99% and latency p95 < 10 s.
- **Threshold** for a series: the highest value at which at least 2 of 3 runs succeed.
- **R99 / R50**: the largest distance with 99% / 50% delivery on a single link.

## 2. Baseline and fixed conditions

Every run uses the baseline values in `docs/SPEC.md` unless the stage says otherwise. Change one
parameter at a time; carry the best value of each series into the next one.

Not tested (fixed by the SPEC): the 100 ms advertising interval and the backoff range.

Fixed conditions for every run:

- Phones at about 1 m height (chair or stand), screens facing the same way.
- Battery above 50% at the start (except stage 7: 100%).
- Mobile data on for the SNTP sync; nothing else running.
- Note in the journal: date, time, place, weather, crowd/noise, phone placement, anything unusual.

## 3. Working procedure

**Before the evening**: charge all phones, install the same app build on all, check that each
phone has a unique phone number in the app, print the plan for the evening.

**Each run**:

1. Set the parameters on the coordinator phone.
2. JOIN; wait until all expected phones have sent HELLO.
3. START; check that every phone reaches ARMED, then RUNNING.
4. Don't touch the phones until DONE (unless the stage says to move them).
5. Write the run number and conditions in the journal.

**After the evening**:

1. `tools/collect_logs.sh logs` with the phones on USB.
2. `python tools/analysis/analyze_run.py logs/run_XXXX` for every run.
3. `python tools/analysis/analyze_sweep.py logs --p95-limit-ms 10000` for the series.
4. Disqualify runs where a phone did not reach ARMED, crashed, or had no clock offset; rerun them.
5. Never commit logs from real phones (`AGENTS.md` §9).

## 4. Stage 0 — Smoke test

**Goal**: prove the full chain works before spending evenings on experiments.

**Layout**: 3 phones on a table, 1–2 m apart.

| Parameter | Value |
|---|---|
| Phones | 3 |
| Rate per phone | 0.5 msg/s |
| Messages per run | 30 |
| Runs | 2 |

**Expect**: delivery 100% or very close; 3 CSVs with a known (non-null) clock offset; no CORRUPT,
ADV_ERROR or SCAN_ERROR; about 10–20 copies heard per message (RECEIVED + DUPLICATE).

**Conclude**:

- All correct → go to stage 1.
- Delivery below 100% with 3 close phones is almost certainly a bug, not a radio limit. Stop and fix.
- Very few DUPLICATE (1–2 per message): the controller filters repeated advertisements. Not a bug,
  but record it: it changes how duplicate counts read in every later stage.

## 5. Stage 1 — Single-link range

**Goal**: measure how far one hop reaches and how reliably, per PHY and TX power. R99 sets the
spacing for stages 4 and 5.

**Layout**: park, straight open line. 2 phones on chairs at 1 m height, screens facing each
other.

| Parameter | Value |
|---|---|
| Phones | 2 (both send) |
| Rate per phone | 1 msg/s |
| Messages per run | 60 |
| Distance | 1, 5, 10, 20, 30, 50, 75, 100, 150 m |
| PHY | 1M, 2M, Coded (TX power HIGH) |
| TX power | also LOW, 2M only |
| Runs | about 36, one per combination |

**Steps**:

1. Start at 1 m; run the three PHYs and LOW, then move one phone to the next distance.
2. Measure distance with a tape or a measuring app; record it for every run.
3. When delivery falls below 50% at two consecutive distances for a PHY, stop that PHY.
4. Phones need internet only for JOIN. At long distances, JOIN close together and walk apart
   before the start (15 s).

**Measure**: delivery %, copies heard per message, mean RSSI, per distance and PHY.

**Expect**: delivery near 100% up to some distance, then a sharp drop; copies per message fall
well before delivery does (the safety margin); Coded reaches 2–4× farther than 2M; LOW is
shorter than HIGH.

**Conclude**:

- R99 and R50 per PHY.
- Spacing for stages 4–5: 0.6 × R99 at 2M (0.5 if copies are already low at R99).
- If Coded is not much farther than 2M on our phones, drop it from later stages.
- Keep the RSSI-vs-distance curve: it explains the RSSI-based backoff later.

## 6. Stage 2 — Capacity in one room

**Goal**: find the maximum total load when every phone hears every other phone (the worst case
for the air), and see what breaks first.

**Layout**: one room, phones on tables 1–3 m apart, baseline parameters.

| Phones \ rate (msg/s) | 0.2 | 0.5 | 1 | 2 | 5 |
|---|---|---|---|---|---|
| 3 | ✓ | ✓ | ✓ | ✓ | ✓ |
| 5 | ✓ | ✓ | ✓ | ✓ | ✓ |
| 8 | ✓ | ✓ | ✓ | ✓ | |
| 10 | ✓ | ✓ | ✓ | ✓ | |
| 15 | ✓ | ✓ | ✓ | ✓ | |

**Steps**:

1. In each row, start at the lowest rate and go up.
2. Run each point twice.
3. Stopping rule: rerun the first failed point once; if 2 of 3 fail, the row ends.
4. Messages per run = rate × 150 (e.g. 300 at 2 msg/s).
5. Order: the 15-phone row first (it feeds stage 3), then 3, 5, 8, 10.

**Expect**: about 100% up to some load, then a knee; queue depth and p95 rise just before the
knee; suppression % rises with the number of phones.

**Conclude**:

- Threshold per phone count: the highest rate that passed.
- Total load at the threshold (phones × rate):
  - About the same in every row → the air is the limit; the result is "the mesh carries X msg/s",
    shared between users.
  - Smaller with more phones → density itself costs; each extra phone adds relays.
- What broke first: use the diagnosis table (§13). It decides what stage 3 tests first.

## 7. Stage 3 — Parameter tuning

**Goal**: find the burst, K, PHY and packet size that give the highest capacity.

**Layout**: as stage 2, 15 phones in one room, at about 80% of the stage-2 threshold for 15 phones.
Near the threshold the differences are visible; far below it everything passes.

One parameter at a time; the best value stays for the next series.

| Series | Parameter | Values | Runs |
|---|---|---|---|
| 3a | Burst (burstMs) | 500, 1000, 1500, 2000, 3000 | 10 |
| 3b | K | 1, 2, 3, 4 | 8 |
| 3c | PHY | 1M, 2M, Coded | 6 |
| 3d | Packet size | 60, 120, 220 bytes | 6 |

**Expect**:

- Burst: a U-curve. Too short → fewer copies, more loss; too long → queue fills, latency grows.
- K: in one room everyone is a neighbour, so K=1 probably works with the fewest transmissions.
  K is really tested in stage 4.
- PHY: 2M best for capacity, Coded worst (up to 8× longer airtime).
- Packet size: smaller is less airtime, but the gain is probably small; BLE headers dominate.

**Conclude**:

- Burst: the shortest that keeps 99%.
- K: the lowest that keeps 99%; final decision after stage 4.
- PHY: 2M as default if it clearly wins; Coded is kept for the range question in stage 4.
- Packet size: if 60 bytes gives much higher capacity, that matters for product design
  (consider shorter messages).
- Afterwards, rerun the stage-2 row for 15 phones with the new values to see how much the
  threshold rose.

## 8. Stage 4 — Multi-hop line and TTL

**Goal**: how far the mesh reaches over many hops, the smallest TTL that reaches the end, and
whether K or Coded change that. The only stage where suppression (K) is really tested, because
not everyone is a neighbour.

**Layout**: park, 15 phones in a straight line on chairs at 1 m height, spacing d = 0.6 × R99
(stage 1, 2M). Example: R99 = 40 m → d = 24 m, line about 340 m.

| Parameter | Value |
|---|---|
| Rate per phone | 0.2 msg/s (30 messages) |
| Settings | best from stage 3 |
| Coordinator | phone 8 (middle): `CONTROL_TTL` is 7, so JOIN and START reach both ends |

| Series | Variable | Values | Runs |
|---|---|---|---|
| 4a | TTL | 3, 5, 7, 10, 14 | 10 |
| 4b | K | 1, 2, 3 | 6 |
| 4c | PHY (same layout) | 2M, Coded | 4 |
| 4d | Spacing | 0.4, 0.6, 0.8 × R99 | 6 |

**Steps**:

1. Mark positions with a tape or measured steps; record each phone's distance from phone 1.
2. For 4d, move all phones to the new spacing.
3. JOIN and START travel over hops too; check that all 15 reach ARMED. If not, that is already a
   result: control does not reach the end.

**Measure**: delivery by distance (from phone 1 to each phone, and from each phone to phone 15);
hop distribution by distance; latency by hop count; transmissions per message and suppression %.

**Expect**:

- TTL: each phone reaches about 2 neighbours, so a 15-phone line needs about 7 hops. TTL 3 and 5
  do not reach the end, 7 barely, 10 safely.
- K=1: fewer transmissions but "holes": a phone suppressed because it heard a neighbour on the
  same side.
- Coded: fewer hops along the same line, since each hop is longer.
- Spacing 0.8: more loss. Spacing 0.4: more relays and maybe more suppression.

**Conclude**:

- Recommended TTL: the smallest that reaches phone 15 with 99% delivery, plus 2 for margin.
- Total range: the distance to the farthest phone with 99% delivery. **This is the number for the
  client.**
- Time per hop: the slope of latency vs hops; it says how long a message needs per kilometre.
- K: if K=1 lowers delivery at the far end, keep 2; otherwise K=1 saves transmissions.
- Spacing: the lowest density that still works — the number for planning deployment in a city
  (how many phones per 100 m).

## 9. Stage 5 — 2-D grid under load

**Goal**: a layout closer to a city: a grid with parallel paths and load from every direction.
Shows whether suppression and backoff that worked on a line also work when each phone has
several neighbours.

**Layout**: park, 4×4 grid (16 points, 15 phones, one corner empty), neighbour spacing 0.6 × R99,
coordinator in the centre.

| Parameter | Value |
|---|---|
| Settings | best from stages 3–4 (including TTL and K) |
| Rate per phone | 0.2, 0.5, 1, 2 msg/s |
| Messages per run | rate × 150 |
| Runs | 2 per rate, 8 in total, plus 1 near the threshold |

**Steps**:

1. Mark the 16 points and record (x, y) for every phone number.
2. Raise the rate step by step, with the stage-2 stopping rule.
3. Don't move phones between runs, so the rates compare cleanly.

**Expect**: a lower threshold than stage 2, since each message takes several hops and each hop
adds transmissions; suppression % between the room and the line; corner phones, with the fewest
neighbours, lose messages first.

**Conclude**:

- Field capacity: the highest rate with 99% delivery. **This is the realistic number for a city**,
  not the room number.
- The ratio between this threshold and the stage-2 threshold is the "cost of hops"; use it to
  estimate capacity for larger layouts.
- Failure matrix: losses concentrated in far pairs → TTL or flooding; concentrated in one phone →
  phone problem (see §13).

## 10. Stage 6 — Mobility

**Goal**: check the mesh keeps working while some people move, as in a real city: neighbours
change, hops break and form again.

**Layout**: the stage-5 grid stays. 5 phones go to people walking at normal pace, phone in pocket
or hand; 10 stay in place.

| Parameter | Value |
|---|---|
| Rate per phone | 0.2 msg/s |
| Duration | 10 minutes (120 messages per phone) |
| Runs | 2–3 |
| Route | walk around and through the grid, and leave it for a minute and come back |

**Steps**:

1. Each walker notes in the journal when they left the grid and when they came back.
2. One run with the phone in hand, another in a pocket (the body blocks the signal and shortens range).

**Expect**: static phones keep about 99%; a walker out of range loses that minute's messages
(expected: no store-and-forward, DTN is out of scope); inside the grid walkers get almost
everything; in a pocket range drops and maybe more hops.

**Conclude**:

- Delivery to walkers while inside the grid close to the static phones → movement does not break
  the flooding. This is the key result.
- Losses match the exit times in the journal → a coverage limit, not a protocol limit.
- Losses inside the grid too → a problem, e.g. the controller stops scanning with the screen off
  while the phone moves. Check STATS for SCAN_ERROR or a drop in receive rate.

## 11. Stage 7 — Battery and long run

**Goal**: how long a phone lasts as a mesh node, and whether the app survives a long time with the
screen off. Some Android builds (Xiaomi, Samsung, Huawei) kill background services.

**Layout**: one room or home, 15 phones charged to 100% at start.

| Parameter | Value |
|---|---|
| Rate per phone | 0.1 msg/s |
| Duration | 2 hours (720 messages per phone) |
| Screen | half the phones screen off, half screen on |
| Runs | 1 |

**Steps**:

1. On every phone turn off battery optimisation for the app, per brand
   (as in dontkillmyapp.com).
2. Record battery % at start and every hour. **Manual until the code logs it** (see the proposed
   code changes).
3. Don't touch the phones during the run.

**Expect**: about 3–8% per hour depending on the phone, because scanning is continuous; screen on
uses much more; on some phones the service stops — STATS stop and that phone's messages vanish
mid-run.

**Conclude**:

- Expected working hours per brand: 100 / consumption per hour, screen off. **The number for the
  client.**
- A phone that stopped: record brand and version. A product issue (wake lock, OEM settings), not
  a radio limit.
- Delivery falling over time without a stop: scanning probably weakens after about 30 minutes
  (Android throttles long scans). Justifies a periodic scan restart.

## 12. Stage 8 — Proof run

**Goal**: the client demo. 15 phones in a realistic 2-D layout, high load, best parameters, 99%
delivery.

**Layout**: park, irregular layout: phones scattered like people in a neighbourhood, average
spacing about 0.6 × R99, some at far edges so several hops are needed. Document with a map or a
drone photo.

| Parameter | Value |
|---|---|
| Settings | final from stages 3–4 |
| Rate | 80% of the stage-5 capacity (3 runs), then 100% (1 run) |
| Messages per run | rate × 300 (5 minutes) |

**Steps**: as the working procedure; run `analyze_run` on site after each run. If a run is
disqualified (e.g. a phone did not reach ARMED), rerun it.

**Expect**: 80% runs: ≥ 99% delivery and p95 < 10 s. 100% run: delivery close to the threshold,
maybe slightly below.

**Conclude**:

- Three passing 80% runs are the proof: "15 phones, X msg/s total, Y m, 99%".
- A failed run: diagnose with §13. If one phone caused it, report it and rerun without it only as
  an extra check, not a replacement.
- The report includes the layout map, failure matrix, latency plot and parameters.

## 13. Reading results and diagnosis

| Metric | Meaning |
|---|---|
| deliveryPct | Share of (sender, receiver) pairs where the message arrived, of all that should have |
| Failure matrix | Delivery per phone pair; shows exactly where losses are |
| latency p50 / p95 | Median latency, and the time by which 95% of messages arrived |
| txPerMessage | Transmissions (original + relays) needed per message |
| suppression % | Share of possible relays cancelled by K |
| maxQueueDepth | Deepest send queue on a phone |
| hops | Hops a message took to arrive |

When delivery falls, find the first matching sign:

| What you see | Likely cause | What to do |
|---|---|---|
| Many DROPPED_QUEUE, maxQueueDepth at the cap | Queue full: more to send than the radio can | Shorter burst, or this is the threshold |
| Many ADV_ERROR "too many advertisers" | The controller ran out of AdvertisingSets | Shorter burst; record the model, it is a hardware limit |
| No errors, queue fine, messages just don't arrive | Air collisions: too many transmissions at once | Lower K or shorter burst; probably the channel's real limit |
| Losses concentrated in far pairs | TTL too short, or a coverage hole | Higher TTL; check suppression (K) in that area |
| Very high suppression %, losses at the edges | Suppression too aggressive | Higher K |
| Losses concentrated in one phone (a row or column in the matrix) | Phone problem: battery saver, OEM bug, bad position | Check its CSV (STATS, SCAN_ERROR); replace phone or position |
| p95 rises a lot before delivery falls | Queue starts to grow | Early warning: close to the threshold |
| CORRUPT | Packet decoding problem | Bug: stop and report |

Rule of thumb: look at the failure matrix first. Losses spread evenly → a network limit.
Concentrated → a local problem (phone, position, distance).

## 14. Schedule

About four weeks: **two park evenings a week**, and everything done in a room or at home on
**weekends**, separately.

| When | What | Where |
|---|---|---|
| Opening weekend | Stage 0, then stage 2 (room capacity) | Home |
| Week 1, evening 1 | Stage 1: 1–50 m | Park |
| Week 1, evening 2 | Stage 1: 75–150 m, reruns | Park |
| Weekend 1 | Stage 3 (parameter tuning), rerun the stage-2 row for 15 phones | Home |
| Week 2, evening 1 | Stage 4: TTL and K | Park |
| Week 2, evening 2 | Stage 4: PHY and spacing | Park |
| Weekend 2 | Stage 7 (battery, 2 h), reruns of failed room runs | Home |
| Week 3, evening 1 | Stage 5: 4×4 grid | Park |
| Week 3, evening 2 | Stage 6: mobility, stage-5 reruns | Park |
| Week 4, evening 1 | Stage 8: proof run | Park |
| Week 4, evening 2 | Buffer | Park |

Dependencies: stage 3 needs the stage-2 threshold; stages 4–5 need R99 (stage 1) and stage-3
settings; stage 8 needs everything. If an evening is cancelled (rain, missing phones), shift the
rest; never skip a stage. That is what the week-4 buffer evening and the free last weekend are for.
Analyse each session the next day so the next session uses the results.

## 15. Deliverables

| Deliverable | Stage |
|---|---|
| Single-link range (R99, R50) per PHY and power | 1 |
| Maximum room capacity: total msg/s per phone count | 2, 3 |
| Recommended parameters: burst, K, PHY, packet size, TTL | 3, 4 |
| Mesh range: total distance on a 15-phone line, latency per hop | 4 |
| Field capacity in a 2-D layout | 5 |
| Behaviour with mobility | 6 |
| Battery hours per model; models with problems | 7 |
| Proof run: 15 phones, high load, 99% delivery | 8 |

Each stage gets a results table (settings, runs, delivery, p95, notes) and plots from
`analyze_sweep`. The report ends with conclusions and recommendations: phones per km², what
limits first (air, queue, battery, model), and which system changes would raise the threshold.
