# MeshCity PoC — Plan to Wednesday 2026-12-02

Each task = one branch + one PR. Owner in brackets. "Needs" = must be merged (or stacked on)
first.

## Milestones

| When (Asia/Jerusalem) | Milestone |
|---|---|
| Sun 29.11 night | M0: repo, docs, C1 contracts PR opened |
| Mon 30.11 morning | M1: C1 merged; both agents work in parallel |
| Mon 30.11 evening | M2: everything merged into `dev`; first test on 2–3 phones |
| Tue 01.12 | M3: 5 → 15 phones; fixes; analysis on real logs; `dev` → `main` |
| Wed 02.12 | M4: experiment series A–D on 15 phones |

## Claude

| Id | Task | Needs |
|---|---|---|
| C1 | **Contracts**: Gradle project, version catalog, Spotless/ktlint, `.editorconfig`, CI workflow, `contract/` package (all types and interfaces in ARCHITECTURE §5 with KDoc), `MeshApp` skeleton, manifest, empty package folders | — |
| C2 | `packet/`: PacketCodec, PayloadPattern, ControlPayload, HelloPayload + tests with SPEC §4.4 vectors | C1 |
| C3 | `engine/`: DedupGate, TtlGate, RssiGate, RelayScheduler, MeshEngine (event loop, STATS) + tests with fake Radio/Clock | C2 |
| C4 | `radio/`: CapabilityProbe, BleAdvertiser, BurstQueue, BleScanner, BleRadio | C1 |
| C5 | `service/` + `MeshApp` wiring: MeshService (foreground), AppGraph construction, permission checks | C3, C4, G1, G2 |
| C6 | Phone integration fixes (with the humans) | M2 |

## Gemini

| Id | Task | Needs |
|---|---|---|
| G1 | `metrics/`: EventLogger (CSV per SPEC §8), LiveStats, CompositeEventSink + tests | C1 |
| G2 | `run/`: SntpClient, ClockSync, Roster, TrafficGenerator, RunController (SPEC §7) + tests with a fake MeshEngineApi | C1 |
| G3 | `ui/`: MainActivity, SetupScreen, RunScreen (ARCHITECTURE §7), `strings_ui.xml` | C1, G2 (stack) |
| G4 | `tools/`: collect_logs.sh, analyze_run.py, analyze_sweep.py, pyproject, pytest on `docs/samples` | — |
| G5 | Phone integration fixes (with the humans) | M2 |

G4 needs nothing from Claude and can start immediately.

## After integration (humans)

- Number the phones 1–15 with stickers; set each phone's originId in Setup.
- Check every phone's capability screen; note phones without extended advertising.
- Run series A–D from ARCHITECTURE §8; collect logs; run the analysis.
