# MeshCity — Code conventions

Both agents follow this file exactly, so the code reads as if one person wrote it.
Formatting is enforced by tools (Spotless + ktlint, ruff); everything else here is enforced in
review.

## 1. Language

- Code, identifiers, comments, KDoc, commit messages, PRs, issues: **English**.
- Status updates may add Hebrew, but the fixed format in `AGENTS.md` stays in English.

## 2. Kotlin

### 2.1 Formatting

- ktlint (official Kotlin style) through Spotless. Run `./gradlew spotlessApply` before every
  commit; CI runs `spotlessCheck`.
- 4-space indent, max line length 120, trailing commas allowed, no wildcard imports.
- `.editorconfig` in the root is the source of truth.

### 2.2 Naming

| Thing | Style | Example |
|---|---|---|
| Package | lowercase, singular | `com.citymesh.poc.engine` |
| Class, interface, object, enum | PascalCase, noun | `RelayScheduler`, `PacketType` |
| Interface implemented elsewhere | noun; `Api` suffix only for the three cross-team APIs | `Radio`, `MeshEngineApi` |
| Function | camelCase, verb | `scheduleRelay()`, `decode()` |
| Property, variable | camelCase | `queueDepth` |
| Compile-time constant | UPPER_SNAKE in `contract/Constants.kt` or a companion object | `HEADER_SIZE` |
| Enum entry | UPPER_SNAKE | `PacketType.DATA`, `EventType.DROPPED_TTL` |
| Boolean | `is`/`has`/`can` prefix | `isCoordinator`, `hasExtendedAdvertising` |
| Test class | `<ClassUnderTest>Test` | `PacketCodecTest` |
| Test function | backticks, sentence | `` fun `decode rejects wrong length`() `` |

- **Units in names**, always: `burstMs`, `startAtMs`, `rssiDbm`, `offsetMs`, `graceSec`,
  `rateMilliPerSec`. No bare `timeout` or `delay`.
- Use the SPEC's field names exactly (`originId`, `lastHopId`, `seq`, `ttl`, `hops`, `sentAt`).
- One top-level public class per file; file named after it.

### 2.3 Design rules

- Pure logic has no Android imports (`packet`, `engine`, `run` except `SntpClient`, `metrics`
  except file writing). Android types stay in `radio`, `service`, `ui`, and file I/O classes.
- Time only through `contract.Clock` (`nowMs()`); randomness only through an injected
  `kotlin.random.Random`. Never call `System.currentTimeMillis()` or `Random.Default` in logic.
- Concurrency: the engine is a single coroutine reading a `Channel`; other components post
  events to it. No `synchronized`, no locks, no `GlobalScope`, no `runBlocking` outside tests.
  BLE callbacks never do work themselves; they post and return.
- Errors: expected failures are values (`sealed interface DecodeResult { Ok; Error(reason) }`);
  exceptions only for programmer errors. Never swallow an exception silently: log an event or
  rethrow.
- No `!!`. No `lateinit` in pure logic. Prefer `val`, immutable data classes, and `when` over
  `if` chains on enums.
- Bytes: `ByteBuffer.order(ByteOrder.BIG_ENDIAN)`. Unsigned fields are held in the next larger
  signed type (`u8`/`u16` → `Int`, `u32`/`u48` → `Long`) and range-checked in the codec.
- Constructor injection everywhere; objects are built only in `MeshApp` (manual DI).
- Keep functions short (aim for under 40 lines) and classes focused on one job.
- No new dependencies without a `question` issue (see `AGENTS.md`).

### 2.4 Documentation

- KDoc on every public class, interface, function and non-obvious property.
- First sentence says what it does; then cite the SPEC section: `See SPEC §5.3.`
- Comments explain **why**, not what. No commented-out code. `TODO(#issue)` only, linked to an
  issue.

### 2.5 Logging

- Measurement data goes only through `EventSink` (it ends up in the CSV).
- Debug logging: `android.util.Log` with tag `MeshCity/<ClassName>`, in Android classes only.
  Never log every received packet to Logcat (too slow at high rates).

### 2.6 Compose

- Screens are stateless composables taking state and callbacks; state lives in the run
  controller / live stats `StateFlow`s and is collected with `collectAsStateWithLifecycle()`.
- User-visible strings in `res/values/strings_ui.xml`.
- Plain Material3, no custom theme work: this is a test tool.

### 2.7 Tests

- JUnit 4 + `kotlinx-coroutines-test` (`runTest`, virtual time) with a fake `Clock`, a seeded
  `Random`, a fake `Radio` and a recording `EventSink`.
- The SPEC test vectors (§4.4) are tests in `test/packet/`.
- One behaviour per test; name says the behaviour.

## 3. Python (`tools/analysis`)

- Python 3.11+, `ruff check` and `ruff format` (line length 100), type hints on all functions.
- `snake_case` functions and variables, `PascalCase` classes, `UPPER_SNAKE` constants.
- Column names exactly as in SPEC §8.2 and §9.
- CLI with `argparse`; every script has `main()` and `if __name__ == "__main__": main()`.
- Docstrings on every public function. pytest tests use `docs/samples/run_0001/`.

## 4. Shell

- `#!/usr/bin/env bash` and `set -euo pipefail`; quote every variable; `shellcheck`-clean.

## 5. Commits

[Conventional Commits](https://www.conventionalcommits.org/), scope = package or area:

```
feat(engine): add RSSI backoff to RelayScheduler

Implements SPEC §5.2. Weak signals relay first.

Agent: claude
```

- Types: `feat`, `fix`, `test`, `refactor`, `docs`, `build`, `ci`, `chore`.
- Scopes: `contract`, `packet`, `engine`, `radio`, `service`, `run`, `metrics`, `ui`, `tools`,
  `docs`, `build`.
- Every agent commit ends with the trailer `Agent: claude` or `Agent: gemini` (plus any
  attribution trailer the agent's own tool requires).
- One logical change per commit; never mix formatting-only changes with logic.
