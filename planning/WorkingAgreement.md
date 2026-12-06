# Working Agreement

> Replaces execution/SYSTEM, Workflow, DefinitionOfReady, DefinitionOfDone, ReviewChecklist, SprintRules, the story/task/epic/phase/sprint templates, and AgentGuardrails (originals in `planning/archive/`). Applies to humans and agents. Since 2026-12-07 the work is organized by the epic graph in `docs/breakdown/`; the story files, ROADMAP, STATE and the autopilot are archived.

## 1) Authority (highest wins on conflict)

1. `planning/product/Product.md`: principles, non-goals, hard constraints.
2. Accepted ADRs in `planning/decisions/`. A **Proposed** ADR is not authority.
3. `docs/breakdown/RULES.md` and the launch scope in `docs/breakdown/OVERVIEW.md` (they override the phase sections of `Scope.md`).
4. `planning/architecture/Architecture.md`.
5. Concern docs: product (`Scope.md`, `features/`, `Monetization.md`, `ContentSafety.md`, Systems docs), architecture (`DataContracts.md`, `Security.md`, …), design (`screens/*.md`).
6. The epic's own folder (`docs/breakdown/epics/NN-<id>/`), for what to do now.

`planning/archive/` is never authority. The PoC repository is reference only. A lower source that contradicts a higher one is stale: fix the lower doc, never copy it into code.

## 2) Work loop (the `epic` skill runs this)

1. Pick an epic whose dependencies are Done (the SessionStart hook lists the ready ones) and run `/epic <id>`. It resumes from the epic's git-ignored `progress.md` if there is one.
2. A new epic starts with **frame**: the journey flow, screens, backend needs and chunks, written into `epic.md`.
3. Each chunk is session-sized: brainstorm with the owner → HTML mockup (UI chunks) → build → `scripts/verify.sh` green → review agents → draft PR. Branch `NN-short-name` from `main`. Pull only the spec you need, through `spec-scout` when the reading is broad.
4. **close** wires the journey end to end and writes the owner's device test plan. The owner runs it on Android and iOS and files failures as follow-up chunks; the epic is Done after the owner says it passes.
5. Commit (message ends with the Co-Authored-By line), push the branch, open a **draft** PR. Never push to `main`, never force-push. The agent never merges; the owner does.

**Parallel work:** one interactive session plus at most one background session that needs no owner input, in its own worktree, never touching the same files.

## 3) States

Epic (in `epic.md` and the `OVERVIEW.md` index): `Not started` → `Framing` → `Building` → `Owner test` → `Done`. Chunk: `Not started` → `In progress` → `Review` (draft PR open) → `Done` (merged, CI green). `Blocked` carries a one-line reason and who unblocks it.

## 4) Epic files

Templates live in the skills: `.claude/skills/project-breakdown/references/epic-template.md` for `epic.md`, and the `epic` skill's references for screen files and mockups. A chunk is ready when its outcome is testable, the specs it needs exist, its blockers are named, and privacy and monetization implications are stated if it touches them.

## 5) Definition of Done (per chunk)

- [ ] Works on Android **and** iOS (parity is part of done).
- [ ] `scripts/verify.sh --full` is green locally (on Windows, iOS is covered by CI).
- [ ] CI is green on the PR (secret scan, Android, iOS, backend).
- [ ] Tests:
  - ViewModel state transitions;
  - repository round-trip for new fields;
  - a rules test for every allowed and denied case of a changed collection;
  - a regression test for every bug fix.
- [ ] No secrets, no swallowed errors, no layering violations (detekt + Konsist enforce this).
- [ ] The chunk's status in `epic.md` is updated. A changed contract updates its owner doc in the same PR. A changed decision gets an ADR (Proposed until the owner accepts).

## 6) Decide, record, or escalate

| Class | Examples | Action |
|---|---|---|
| Decide alone | Naming and files inside established patterns, refactors that keep contracts, implementation details covered by docs, copy polish within the voice | Just do it |
| Record (ADR, Proposed) | A new reusable pattern, a new dependency with architectural impact, a layer-boundary change, a contract assumption used by several features | Write the ADR, keep working on what doesn't depend on it, list it under "Global open questions" in `docs/breakdown/OVERVIEW.md` |
| Escalate (stop, ask the owner) | Product principles, privacy or safety defaults, monetization posture, security posture, reversing an accepted ADR, changing the launch scope, a feature not in `features/` or the breakdown, two authoritative docs in hard conflict, anything requiring a committed secret | Report the current state, the proposed change, the risk and a recommended default |

When docs leave room for interpretation, choose the option that is safer for privacy, consistent with the ADRs, simpler and in launch scope, and easiest for the next agent to understand.

**Retry ladder (technical problems).** A failing test, build or CI job, a reviewer finding: the first fix plus **at most 2 retries, each with a different approach** (a new root-cause hypothesis or design, not the same fix again). Note each attempt in the epic's `progress.md`. After the third failed attempt, stop and ask the owner. Weakening tests, adding suppressions or baselines, or widening rules to get green is never an attempt.

**Escalate rows skip the ladder.** Anything in the Escalate row above, a dependency on a Proposed ADR, or a step that needs an owner console action goes to the owner at once.

## 7) Never

- Commit secrets or real Firebase configs; read or print them either (hooks block it).
- Plan or ship pay-to-win, paywalls on core actions, passive ads, or weaker privacy defaults.
- Turn the map-first product into a feed-first one.
- Delete passing tests or skip hooks.
- Merge a PR: the owner merges. No `--admin`, no `--auto`, no API merges, no changes to branch protection or repository settings.
- Treat PoC code as precedent. Classify each pattern you borrow as Preserve, Evolve or Reject.
