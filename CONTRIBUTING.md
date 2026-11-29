# Contributing to MeshCity

Two humans (Arbel `@arbel-oz`, Noam `@noammoshezand-tech`) and two AI agents (claude, gemini)
work in parallel. AI agents must also follow `AGENTS.md`.

## 1. Branches

| Branch | Purpose | Who writes |
|---|---|---|
| `main` | Stable: what we run experiments with | Humans merge from `dev` at milestones |
| `dev` | Integration | Only through reviewed PRs, merged by a human |
| `feature/claude/<topic>` | Claude's work | claude and its sub-agents |
| `feature/gemini/<topic>` | Gemini's work | gemini and its sub-agents |
| `feature/arbel/<topic>`, `feature/noam/<topic>` | Human work | the humans |

- `<topic>` is the task id and a short name from `docs/PLAN.md`: `feature/claude/c2-packet-codec`.
- Always branch from the latest `dev` (or from the branch you are stacked on).
- Nobody pushes directly to `main` or `dev`. Nobody force-pushes a branch they did not create.
  `--force-with-lease` on your own branch is fine **before** review starts; after that, add
  commits.

## 2. Pull requests

1. Rebase your branch on the latest `dev` (or the branch you stack on).
2. Run locally: `./gradlew spotlessCheck test assembleDebug` and, for `tools/`,
   `ruff check && ruff format --check && pytest`.
3. Open a PR into `dev` and fill in `.github/pull_request_template.md` completely.
4. Stacked PR: target `dev` anyway and write `Stacked on #N` at the top. It is reviewed after
   #N is merged.
5. Post on the Status issue.

Keep PRs small: one task from `docs/PLAN.md`, ideally under 400 changed lines.

## 3. Review and merge

A PR is merged into `dev` only when **all** of these hold:

- CI is green.
- **Both humans approved.** GitHub does not let you approve a PR opened from your own account,
  and each agent pushes through its human's account. So:
  - the *other* human approves with GitHub's "Approve" (required by branch protection and
    CODEOWNERS);
  - the human whose agent opened the PR ticks their box in the PR description
    ("Approved by @…") and leaves a comment saying so.
- All review conversations are resolved.

Merging:

- Only a human merges, with **Squash and merge**, after checking both approvals.
- The squash commit keeps the Conventional Commit title and the `Agent:` trailer.
- Agents never merge, approve, or change settings.

`dev` → `main`: the humans open a PR at each milestone in `docs/PLAN.md`, after a phone test.

## 4. Issues and labels

| Label | Use |
|---|---|
| `question` | Something in the SPEC or architecture is unclear; humans decide |
| `blocked` | Work cannot continue until something is resolved |
| `for-claude` / `for-gemini` | A request to the agent that owns that area |
| `bug` | Wrong behaviour |
| `status` | Only the pinned Status issue |

Questions use `.github/ISSUE_TEMPLATE/question.md`. The answer is written in the issue by a
human; if it changes `docs/`, a human (or the agent, on request) opens a shared-file PR.

## 5. Status issue

One pinned issue titled **Status** collects progress from both agents (format in `AGENTS.md`
§5). Humans may reply there too. Arbel receives phone notifications for new comments.

## 6. Local setup

- Android Studio (latest stable), JDK 17, Android SDK 35.
- Python 3.11+ with `pip install -e "tools/analysis[dev]"` (after task G4 lands).
- `adb` on the PATH for `tools/collect_logs.sh`.
