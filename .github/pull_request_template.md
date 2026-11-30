<!-- Stacked PR? First line: "Stacked on #N" -->

## Task
<!-- Task id and name from docs/PLAN.md, e.g. "C2 — packet codec" -->

## What changed
<!-- Short list. Cite SPEC sections, e.g. "SPEC §5.3 suppression rule" -->

## Ownership check
- [ ] I only changed files in my own area (AGENTS.md §3), or this is a marked "Shared-file change" with an answered `question` issue: #
- [ ] No new dependencies, or approved in issue #

## Verification
- [ ] `./gradlew spotlessCheck test assembleDebug` passes locally
- [ ] Python: `ruff check && ruff format --check && pytest` passes (if `tools/` changed)
- [ ] SPEC test vectors covered (if `packet/` changed)
- [ ] KDoc / docstrings on public API
- [ ] Reviewed by a separate review agent against docs/SPEC.md and docs/CONVENTIONS.md

### How to verify on a phone (if relevant)

## Open questions
<!-- Links to `question` issues, or "none" -->

## Inspired by (clean-room)
<!-- e.g. "Meshtastic flood router, idea only", or "none" -->

## Approval (one human is enough)
- [ ] Approved by a human (@arbel-oz or @noammoshezand-tech)

Agent: <!-- claude | gemini | human -->
