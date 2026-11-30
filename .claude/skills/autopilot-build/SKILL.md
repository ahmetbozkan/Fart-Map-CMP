---
name: autopilot-build
description: Autopilot phase 2 of 3 (build). Implements a planned story (or bug fix, or docs item) on its branch following the story's Plan, verifies it, records it and opens the draft PR. Run by scripts/autopilot.sh on the model the plan chose; use only when the owner types /autopilot-build.
disable-model-invocation: true
argument-hint: "<STORY-PP-EE-SS | bug #N | EPIC-PP-EE test plan> <branch>"
---

# Autopilot phase 2: build

First read `.claude/skills/autopilot-story/RULES.md` (R1–R6). This session ends when the draft PR is open, or when you must escalate.

Arguments: the work item and its branch, as the plan phase handed them off.

## 0. Orient
1. `git switch <branch>` and `git pull --ff-only` (the branch is pushed). `git status`; keep any work from an interrupted run after checking it.
2. Read only what the work needs:
   - **a story:** the story file (its `## Plan` and `## Decisions` are your instructions; the plan was made on the strongest model, so follow it rather than redesigning). Pull extra spec only where the plan points.
   - **`bug #N`:** `gh issue view <N> --comments` and `.autopilot/bug-<N>.md` (the root-cause hypothesis).
   - **`EPIC-PP-EE test plan`:** `planning/testing/README.md`, the epic's stories (Validation and "not verified" items) and an existing plan as a model.
3. If the plan turns out to be wrong in a way you can't fix within its intent (a missing API, a contradiction with the code), consult the advisor (R4) once; if it still can't work, escalate (R5) rather than inventing a different design.

## 1. Implement and verify
- Implement with the matching skills (`new-feature`, `firestore-change`, `cloud-function`, `platform-capability`, …), exactly as `implement-story` steps 6–7 describe. For a bug: first a failing test that reproduces it where testable, then the fix.
- `/verify --full` until green. Commit in logical steps; push early with `git push -u origin <branch>`.
- Every failure goes through the retry ladder (R3).

## 2. Record and open the PR
1. Tick the story tasks, fill `## Evidence`, set the story to `Done`, tick it in `ROADMAP.md`, and update `planning/STATE.md` as if the PR were merged: "Now" keeps at most 5 items (fold finished epics into one line; never add a line per story), "Next" says what comes next. "Merged" and "Done" are the same event because the guard only merges on green CI; if the PR ends up not merging, the ship phase sets these back before escalating.
   - Manual checks go in the story's `## Validation`, not in STATE "Next". The owner tests once per epic.
   - **Last story of the epic** (every other story done or deferred): also tick the epic in `ROADMAP.md`, write `planning/testing/EPIC-PP-EE.md` following `planning/testing/README.md` (gather every story's Validation and "not verified" items; list deferred stories under "Not in this epic"), and make STATE "Next" item 1: run that plan.
   - A deferred story shipping later adds its cases to its epic's existing test plan.
2. Commit, push, write the PR body to `.autopilot/pr-body.md`, then `gh pr create --draft --base main --head <branch> --title "<item>: <title>" --body-file .autopilot/pr-body.md`. The body follows `.github/pull_request_template.md`: summary, story link, DoD checklist, "Decisions made by the agent" (copied from the story), "iOS verified by CI" on Windows, and "Not verified". For a bug, the title is `Fix #<N>: <title>` and the body says `Fixes #<N>`.
3. Add the PR link to the story's Evidence and push.
4. Write status `pr-open` with `story`, `branch`, `pr` and a one-line `summary` (R6), and stop. The ship phase does the reviews, CI and merge in a fresh session.
