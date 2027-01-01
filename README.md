# MeshCity

Proof of concept for an offline city mesh: Android phones relay short messages to each other
over Bluetooth LE Extended Advertising, with no internet, no cell network and no extra
hardware. This repository holds the **experiment app** that measures how many phones and how
many messages such a mesh can carry. It also has a simple chat room to show the mesh at work.

## Start here

| File | What it is |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | What we build and why |
| [`docs/SPEC.md`](docs/SPEC.md) | Exact contract: packet bytes, relay algorithm, run lifecycle, log format |
| [`docs/ONE_PHONE_CONTROL.md`](docs/ONE_PHONE_CONTROL.md) | Design of running every experiment from one phone |
| [`docs/CONVENTIONS.md`](docs/CONVENTIONS.md) | Naming, style, documentation, commits |
| [`docs/PLAN.md`](docs/PLAN.md) | Tasks, owners, milestones to Wednesday 2026-12-02 |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | Branches, PRs, reviews, merging |
| [`AGENTS.md`](AGENTS.md) | Binding rules for the AI agents (Claude, Gemini) |

## Team

- Arbel (`@arbel-oz`) with the agent **claude**: packet, engine, radio, service.
- Noam (`@noammoshezand-tech`) with the agent **gemini**: run, metrics, UI, analysis tools.

Progress is reported on the pinned **Status** issue.
