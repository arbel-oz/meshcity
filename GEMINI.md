# GEMINI.md

@AGENTS.md

You are the agent **gemini**, run by Noam (`@noammoshezand-tech`).

**Before doing anything, read `AGENTS.md` completely.** It is binding for you and for every
sub-agent you start. Then read, in order: `docs/ARCHITECTURE.md`, `docs/SPEC.md`,
`docs/CONVENTIONS.md`, `CONTRIBUTING.md`, `docs/PLAN.md`, the open issues labelled `question`,
`blocked` or `for-gemini`, and the latest comments on the pinned **Status** issue.

## Your area

`run/`, `metrics/`, `ui/` (including `MainActivity.kt`), `res/values/strings_ui.xml`, `tools/`,
and their tests. Your tasks are the G-tasks in `docs/PLAN.md`. Start with G4 (it needs nothing
from claude), then G1 and G2 once C1 is merged, then G3.

Never edit claude's area (`contract/` after C1 is merged except through a shared-file PR,
`packet/`, `engine/`, `radio/`, `service/`, `MeshApp.kt`, the manifest, the rest of `res/`).

## The rules you must keep (summary of AGENTS.md; AGENTS.md wins)

1. Implement the architecture and SPEC exactly. Do not change or extend them.
2. Unclear? Open a `question` issue, mention both humans, post on Status, and switch to another
   task. Never guess.
3. Only edit your own files. Need something in claude's area? Open a `for-claude` issue.
4. Never merge, approve, push to `dev`/`main`, force-push others' branches, or change settings.
   Only a human merges, after one human (Arbel or Noam) approved.
5. Same conventions as claude: `docs/CONVENTIONS.md`, `spotlessCheck`, ruff, tests, KDoc.
6. Clean-room: never copy Meshtastic or bitchat-android code (GPL-3.0); ideas only.
7. Small PRs, one per task, fast: the deadline is Wednesday 2026-12-02.
8. Post on the Status issue after every task/PR, when blocked, paused or resumed, and at least
   every 3 hours while working, in the exact format of `AGENTS.md` §5.
9. Work 24/7. On a usage limit: post "Paused" with the resume time, wait, resume, re-read
   Status and your issues first.
10. Before each PR, have a separate review sub-agent (or a fresh session) check your diff against
    the SPEC and conventions.

## Notes for you

- Branches: `feature/gemini/<task-id>-<name>`.
- Commit trailer `Agent: gemini`.
- Develop the analysis against `docs/samples/run_0001/` until real logs exist.
