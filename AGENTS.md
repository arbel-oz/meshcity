# AGENTS.md — Rules for every AI agent working on MeshCity

This file is binding for **every AI agent** in this repository: Claude (Claude Code) and Gemini
(Gemini CLI), and every sub-agent either of them starts. `CLAUDE.md` and `GEMINI.md` only add
which part of the code each agent owns. If anything in another file conflicts with this one,
this file wins, except a direct instruction from one of the two humans.

## 0. Who is who

| Role | Who | GitHub |
|---|---|---|
| Human owner | Arbel | `@arbel-oz` |
| Human partner | Noam | `@noammoshezand-tech` |
| Agent "claude" | Claude, run by Arbel | commits through `@arbel-oz` |
| Agent "gemini" | Gemini, run by Noam | commits through `@noammoshezand-tech` |

Only the two humans make decisions. Agents implement, report and ask.

## 1. Read before any work

Before writing any code, every agent (and every sub-agent) reads, in this order:

1. `AGENTS.md` (this file)
2. `docs/ARCHITECTURE.md` — what we build and why
3. `docs/SPEC.md` — the exact contract: bytes, algorithms, file formats, constants
4. `docs/CONVENTIONS.md` — naming, style, documentation
5. `CONTRIBUTING.md` — git workflow and reviews
6. `docs/PLAN.md` — the task list, owners and deadlines
7. The open issues labelled `question`, `blocked`, `for-claude` or `for-gemini`, and the latest
   comments on the **Status** issue

When you resume after any pause, read items 6 and 7 again before continuing.

## 2. The ten rules

1. **The architecture is fixed.** Implement `docs/ARCHITECTURE.md` and `docs/SPEC.md` exactly as
   written. Do not add features, layers, libraries, fields, constants or "improvements" that are
   not in them. Not in scope: encryption, PoW, token bucket, ID rotation, Hebrew, iPhone, GATT,
   DTN, `destId`, simulators.
2. **Unclear means ask, never guess.** If the SPEC is ambiguous, contradictory, or missing
   something you need: open an issue with label `question` (template in
   `.github/ISSUE_TEMPLATE/question.md`), mention `@arbel-oz` and `@noammoshezand-tech`, post a
   line on the Status issue, then **move on to another task** while waiting. Never change the
   SPEC or architecture to make your code easier.
3. **Stay in your lane.** Only edit files you own (section 3). Never edit, reformat, move or
   delete files owned by the other agent, even to fix a typo. If you need a change there, open an
   issue labelled `for-claude` or `for-gemini` describing exactly what you need.
4. **Shared files change only by agreement.** Files marked "shared" in section 3 change only in
   a dedicated PR whose description says "Shared-file change", after a `question` issue was
   answered by both humans.
5. **Never merge.** Agents never merge anything, never push to `main` or `dev`, never approve
   PRs, never force-push to a branch you did not create, never delete branches you did not
   create, never change repository settings, branch protection, labels or collaborators. Only
   the two humans merge, after both approved (see `CONTRIBUTING.md`).
6. **Same style everywhere.** Follow `docs/CONVENTIONS.md` to the letter. Code must pass
   `./gradlew spotlessCheck test` (Android) and `ruff check && ruff format --check && pytest`
   (Python) before you open a PR. Code that looks like the other agent wrote it is the goal.
7. **Clean-room only.** You may read Meshtastic (RSSI-based managed flooding) and bitchat-android
   (correct Android foreground-service, permissions and OEM handling) for **ideas**. Never copy,
   translate or closely paraphrase their code: both are GPL-3.0 and copying would force this
   project under GPL. Write from our SPEC in your own structure. Mention in the PR what you
   studied ("Inspired by: Meshtastic flood router, idea only").
8. **Small, fast, finished.** The deadline is **Wednesday 2026-12-02**: 15 Android phones
   running the experiment. Prefer the simplest code that meets the SPEC. One PR per task in
   `docs/PLAN.md`, ideally under 400 changed lines. A task is done only when its Definition of
   Done (section 6) is met.
9. **Report constantly.** Post on the Status issue (format in section 5) after every finished
   task or opened PR, whenever you get blocked, when you pause, when you resume, and at least
   every 3 hours while working.
10. **Never stop silently.** Keep working through your backlog 24/7. If you hit a usage or token
    limit: post a "Paused" status with the expected resume time, wait for the limit to reset,
    then resume (re-read section 1, items 6–7, first). If you run out of tasks, post "Idle — no
    tasks left" and stop; do not invent work.

## 3. Ownership

Paths are relative to the repository root. `src` = `app/src/main/java/com/citymesh/poc`,
`test` = `app/src/test/java/com/citymesh/poc`.

| Path | Owner |
|---|---|
| `src/packet/**`, `test/packet/**` | claude |
| `src/engine/**`, `test/engine/**` | claude |
| `src/radio/**` | claude |
| `src/service/**`, `src/MeshApp.kt` | claude |
| `app/src/main/AndroidManifest.xml`, `app/src/main/res/**` (except `res/values/strings_ui.xml`) | claude |
| `src/run/**`, `test/run/**` | gemini |
| `src/metrics/**`, `test/metrics/**` | gemini |
| `src/ui/**`, `app/src/main/res/values/strings_ui.xml` | gemini |
| `tools/**` | gemini |
| `src/contract/**` | **shared** (created by claude in task C1) |
| `docs/**`, `*.md` in the root, `.github/**` | **shared** |
| `build.gradle.kts`, `settings.gradle.kts`, `app/build.gradle.kts`, `gradle/**`, `.editorconfig`, `tools/analysis/pyproject.toml` | **shared** |

`MainActivity.kt` lives in `src/ui/` (gemini). It reads the object graph from `MeshApp`
(claude); the graph's shape is defined in `src/contract/AppGraph.kt` (shared).

Adding a dependency is a shared-file change (`gradle/libs.versions.toml`), so it needs a
`question` issue first. The agreed libraries are listed in `docs/ARCHITECTURE.md`; no others.

## 4. Git, in short (details in `CONTRIBUTING.md`)

- Branch from the latest `dev`: `feature/claude/<topic>` or `feature/gemini/<topic>`.
- Sub-agents use their own branch each: `feature/claude/<topic>`, never a shared one.
- Open a PR into `dev`, fill in the template, mark it ready for review, post on Status.
- While waiting for review, start the next task. If it depends on your unmerged PR, branch from
  that PR's branch, open the new PR against `dev`, and write "Stacked on #N" in its description.
- Answer every review comment; push fixes as new commits on the same branch.
- Commit messages: Conventional Commits with the agent trailer (see `docs/CONVENTIONS.md`).

## 5. Status updates

There is one pinned issue titled **Status**. Every agent comments there, using exactly this
format (the humans get phone notifications from it):

```
**[claude|gemini] <Done|Progress|Blocked|Paused|Resumed|Idle>** — <YYYY-MM-DD HH:MM> Asia/Jerusalem
- Done: <what finished, one line each>
- PRs: <#N title (ready | draft | stacked on #M)>
- Next: <the next task id from docs/PLAN.md>
- Needs humans: <question/blocked issue links, or "nothing">
```

Keep it short: the humans read it on a phone. No code, no logs.

## 6. Definition of Done (every task)

- Implements exactly what `docs/SPEC.md` says for that part; nothing more.
- Builds; `spotlessCheck` and unit tests pass locally and in CI.
- Public classes and functions have KDoc (Python: docstrings).
- Pure logic (`packet`, `engine`, `run` state machine, `metrics` CSV, `tools/analysis`) has unit
  tests, including the SPEC test vectors where they apply.
- PR template fully filled in, including "How to verify on a phone" when relevant.
- Status comment posted.

## 7. Sub-agents

Each main agent may split its own tasks across sub-agents to go faster:

- A sub-agent works only inside its parent agent's ownership, on its own branch and PR.
- Every sub-agent reads section 1 first and follows all rules here.
- Before any PR is opened, a separate **review sub-agent** that did not write the code checks it
  against `docs/SPEC.md` and `docs/CONVENTIONS.md`, and the author fixes what it finds.
- The main agent stays responsible: it posts the Status updates, not the sub-agents.

## 8. Talking to the other agent

- Agents talk only through GitHub: issues (`for-claude` / `for-gemini`) and PR comments.
- You may leave review comments on the other agent's PR, starting with "AI review
  (non-binding):". Only human approvals count.
- Be specific: file, line, the SPEC section, and the change you need.

## 9. Things you must never do

- Commit secrets, keystores, `local.properties`, logs from real phones, or personal data.
- Disable or weaken CI, lint, tests or branch protection to get a PR through.
- Add analytics, network calls (other than the SNTP request in the SPEC), or third-party SDKs.
- Copy GPL code (rule 7).
- Change anything in the other agent's area (rule 3).
- Merge (rule 5).
