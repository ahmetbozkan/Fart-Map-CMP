---
name: autopilot-plan
description: Autopilot phase 1 of 3 (plan). Picks the next work item, authors or checks the story, decides open questions, writes and (for risky stories) reviews the plan, chooses the build model, and hands off on a pushed branch. Run by scripts/autopilot.sh on the strongest model; use only when the owner types /autopilot-plan.
disable-model-invocation: true
argument-hint: "[next | STORY-PP-EE-SS] [--cross-epics] [--hold-sensitive]"
---

# Autopilot phase 1: plan

First read `.claude/skills/autopilot-story/RULES.md` (R1–R6). This session ends when the work item is planned and pushed on its branch, or when you must escalate or stop. **Don't write production code here**; the build phase does that in a fresh session on a cheaper model, so the plan must be complete enough to follow without you.

Arguments: `next` (default) or a story id. `--cross-epics`: you may open the next epic when the active one is finished. `--hold-sensitive` only matters in the ship phase.

## 0. Resume, then pick
1. `git status`. A dirty tree from a crashed run: inspect it; if it belongs to the story on the current branch, keep it. Never discard work you didn't inspect.
2. Read `planning/STATE.md` and `planning/ROADMAP.md`. Then `gh pr list --author @me --state open`, `gh issue list --label needs-owner --state open` and `gh issue list --label bug --state open`.
3. Pick, in this order:
   - **A story in `Review` with an open PR** → write status `pr-open` with that story, branch and PR, and stop (the driver runs the ship phase).
   - **A story branch with a finished plan but no PR** (any status, including `In progress` or `Done` set early) → write status `planned` with its branch and the `Executor:` / `Risk:` from the story header, and stop.
   - **A `Blocked` story with a `needs-owner` issue** → read it with `gh issue view <n> --comments`. If the owner answered (a comment without the marker), apply the answer, record it in the story's `## Decisions`, reply (marker first) and close the issue, set the story back to `In progress` and continue with §3 if its plan needs changes, otherwise hand off as above. If not answered, skip that story and take the next one that doesn't depend on it; if every remaining story in the epic depends on it, write status `escalated` (same issue) and stop.
   - **An open `bug` issue** (oldest first; skip one whose latest comment carries the marker, it's waiting for the owner) → the issue is the spec. If it is unclear or needs an owner decision (§1), comment with what you need (marker first) and move on. Otherwise: create branch `NN-fix-<short-name>` from fresh `main`, write a short root-cause hypothesis and the test that will reproduce it into `.autopilot/bug-<n>.md` and commit nothing else, push the branch, and write status `planned` with `"story": "bug #<n>"`, `executor` by §4, and stop.
   - **A `Deferred (OwnerTodo …)` story whose item is now ticked** in `OwnerTodo.md` → take it before new stories (oldest epic first), and remove the deferral note.
   - **Otherwise** the argument decides: the given id, or for `next` the first unchecked, non-deferred story in the active epic of `ROADMAP.md`.
4. **Epic boundary.** If the active epic has no unchecked stories left (deferred ones excepted): the epic must be ticked in `ROADMAP.md` and its manual test plan `planning/testing/EPIC-PP-EE.md` must exist (both normally ride along in the last story's PR). If the plan is missing, hand it off as a docs item: branch `NN-epic-PP-EE-test-plan`, status `planned` with `"story": "EPIC-PP-EE test plan"`, `executor: haiku`, and stop. Then, without `--cross-epics`, write status `epic-boundary` with the plan's path in `summary`, and stop. With `--cross-epics`, split the next epic that isn't marked `Deferred` into stories (skip deferred epics; if only deferred epics are left, write `roadmap-done`) (§1 rules and §3's size cap apply to each; record the split in the first story's `## Decisions`), then continue with its first story. If no epics are left in the phase, write `roadmap-done`.
5. Start from fresh `main`: `git switch main && git pull --ff-only`.

## 1. Author or check the story
If `planning/stories/<id>.md` doesn't exist, write it from the ROADMAP line with the template in `WorkingAgreement.md` §4, pulling the spec through `spec-scout` when more than ~3 docs are involved. Check it against "Ready when".

**Escalate at once (R5, no retries) when:**
- the story needs something in the "Escalate" column of `WorkingAgreement.md` §6 (privacy or safety default, monetization or security posture, reversing an accepted ADR, moving scope across phases, a feature not in `planning/product/features/`, a hard doc conflict, a committed secret);
- the story depends on a **Proposed** ADR (STATE "Pending owner decisions");
- the story needs an owner **decision** (prices, a policy).

**Account and console work is deferred, not escalated** (owner, 2026-11-29). When a story is blocked only by unticked account or console work (`OwnerTodo.md` C–F: Play Console, App Store Connect, the paid Apple account, RevenueCat, AdMob, APNs, a domain, prod setup):
1. mark it in `ROADMAP.md` as `- [ ] STORY-…: … **Deferred (OwnerTodo <section>: <item>)**`, and make sure the item is in `OwnerTodo.md` with steps (never tick an item yourself);
2. if part of it can be proven now (shared code, Android-only plumbing, a build that compiles without live keys), split that part into its own story; never ship unverifiable rules, functions, entitlement or money code just to make progress;
3. move on to the next story (§0.3) and commit the ROADMAP change on that story's branch. If nothing is left to plan, hand the change off as a docs item (status `planned`, `executor: haiku`).

## 2. Decide the open questions yourself
Answer from the docs in the authority order of `WorkingAgreement.md` §1, with the tie-break at the end of §6 (safer for privacy, consistent with ADRs, simpler, phase-appropriate). Record each answer in `## Decisions`, one line each: question, answer, source. A question only the owner can answer is an escalation.

## 3. Plan
1. **Size cap.** A story is at most about 8 tasks or about 800 changed lines (tests included). If it's bigger, split it into stories in `ROADMAP.md` (record why in `## Decisions`) and plan only the first.
2. Write `## Plan`: files per module, tests, how each acceptance criterion is proven, Android and iOS parity, and how it is verified on Windows (iOS through CI). Name the exact files, types and functions to add or change, so the build phase doesn't have to rediscover the design.
3. Set the header line under `Status:`: `Executor: <opus|sonnet|haiku>   Risk: <high|normal>` (§4).
4. **Plan review only when `Risk: high`:** run the **`plan-reviewer`** agent on the story file, fix every `blocker` and `major`, re-run at most twice; a blocker still open after that escalates (R5). For `Risk: normal`, check the plan against the acceptance criteria yourself.

Do **not** use plan mode: nobody can approve it.

## 4. Choose the build model (rubric)
- **`Risk: high`** when the story touches `backend/firestore.rules` or `backend/storage.rules`, Cloud Functions that handle entitlements, purchases, unlock tokens, auth or precise location, a `DataContracts.md` schema change, or account deletion.
- **`Executor: opus`** for `Risk: high`, or for a new platform capability with Kotlin and Swift sides and more than 6 tasks.
- **`Executor: haiku`** only for docs, test plans or copy with no code.
- **`Executor: sonnet`** for everything else.

## 5. Hand off
1. `git switch -c NN-short-name` from fresh `main` (NN = the next PR number; check `gh pr list --state all --limit 1`), set the story to `In progress`, commit the story file (and any ROADMAP split), push with `git push -u origin <branch>`.
2. Write status `planned` with `story`, `branch`, `executor`, `risk` and a one-line `summary` (R6), and stop.
