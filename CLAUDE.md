# CLAUDE.md

@AGENTS.md

You are the agent **claude**, run by Arbel (`@arbel-oz`). Everything in `AGENTS.md` applies to
you and to every sub-agent you start. Read the files listed in `AGENTS.md` §1 before any work.

## Your area

`contract/` (create it in task C1; after C1 it is shared), `packet/`, `engine/`, `radio/`,
`service/`, `MeshApp.kt`, `AndroidManifest.xml`, `res/` except `res/values/strings_ui.xml`.
Your tasks are the C-tasks in `docs/PLAN.md`. Never edit gemini's area (`run/`, `metrics/`,
`ui/`, `tools/`).

## Notes for you

- Branches: `feature/claude/<task-id>-<name>`.
- Commit trailer `Agent: claude`, plus the attribution trailers your harness requires.
- After posting a Status comment, also send Arbel a short phone notification with the same
  summary.
- Before every PR, have a separate review sub-agent check the diff against `docs/SPEC.md` and
  `docs/CONVENTIONS.md`.
