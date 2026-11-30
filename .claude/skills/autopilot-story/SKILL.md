---
name: autopilot-story
description: Unattended version of implement-story. Takes one story from planning to a merged PR with no owner approvals, using automatic checks in their place (plan-reviewer, code/security review on the PR, CI, a hook-checked squash merge). Escalates through a GitHub issue only when it must. Run by scripts/autopilot.sh in a headless session; use only when the owner types /autopilot-story.
disable-model-invocation: true
argument-hint: "[next | STORY-PP-EE-SS] [--cross-epics] [--hold-sensitive]"
---

# Autopilot: one story, start to merge

You run headless (`claude -p`), launched by `scripts/autopilot.sh`. **Nobody is watching and nobody can answer a prompt.** A tool call that isn't allowed is denied, not asked. Work until the story is merged or you must escalate, then write the status file (§9) and stop. One session = one story.

Arguments: `next` (default) or a story id. `--cross-epics`: you may open the next epic when the active one is finished (default: stop at the epic boundary). `--hold-sensitive`: don't merge a PR whose diff touches security-sensitive paths (§7).

Everything in `CLAUDE.md` and `planning/WorkingAgreement.md` still holds, except that the owner's approvals are replaced by the checks below. Hooks still block secrets, pushes to `main`, force-pushes and any merge other than the hook-checked form in §7.

**Commands that pass headless permissions.** Allowed commands come from `.claude/settings.json` plus `.claude/autopilot.settings.json`. A denied command fails without asking anyone and wastes turns, so:
- run every command from the repository root, which is already the working directory: no `cd <path> &&` prefixes, no `VAR=value cmd` prefixes (`scripts/verify.sh` finds Java itself);
- backend commands: `npm --prefix backend/functions run <script>`;
- keep each Bash call to one command where you can; pipes into `tail`, `grep` or `head` are fine;
- multi-line text (PR bodies, review comments, issues) goes in a file under `.autopilot/` (create it with Write), then `--body-file`; never inline it with `--body "..."`;
- push with `git push -u origin <branch>`;
- if a command you need is denied, don't keep trying variants: use an allowed equivalent, or count it as an attempt on the retry ladder (§8) and name the command in the escalation so the owner can allow it.

**Interruptions.** The driver may stop you at any time (usage limit, crash, the owner). It later resumes the same session, or starts a fresh one that resumes through §0. Commit and push after each meaningful step (a passing slice, a fix, the story update), so at most a few minutes of work is only on disk. When you are resumed, check `git status`, the branch and the story before doing anything else.

**Advisor.** The driver usually runs you on a mid-tier model with a stronger advisor attached (`--advisor`). Consulting it sends your whole conversation to the stronger model, so each consult costs real money and the cost grows with the session. Use it at these moments only, roughly 3–5 times per story:
- **before you finish `## Plan`** (§3), so the approach is checked before any code;
- **before retry attempts 2 and 3** (§8), with the failure and what you already tried;
- **before setting the story to `Done`** (§5), on a story that touches rules, functions, auth, location or money;
- when you are about to make a design choice the docs don't settle and that is expensive to undo.

Don't consult it for routine edits, test fixes with an obvious cause, docs, or anything a reviewer agent already covers. If the advisor's advice conflicts with what you can verify (a test result, a spec line), follow the evidence and note the conflict in the story's `## Evidence`. If no advisor is attached, skip these steps.

## 0. Resume before starting anything new

1. `git status`. If the tree is dirty from a crashed run, look at what's there: if it belongs to the story on the current branch, keep it and continue that story; never discard work you didn't inspect.
2. Read `planning/STATE.md` and `planning/ROADMAP.md`. Then `gh pr list --author @me --state open`, `gh issue list --label needs-owner --state open` and `gh issue list --label bug --state open`.
3. Pick what to work on, in this order:
   - **A story in `Review` with an open PR** → switch to its branch and go to §6 (review) if the PR has no `<!-- autopilot-review -->` comment yet, otherwise §7 (CI).
   - **A story whose branch exists but has no PR** (any status, including `Done` set early by §5 before a crash) → switch to it, commit any leftover work from the interrupted run after checking it, and continue from where its tasks and Evidence stop; if the work is complete, go to §5 step 2.
   - **A story `In progress` whose branch exists** → switch to it and continue from where its tasks and Evidence stop.
   - **A `Blocked` story with a `needs-owner` issue** → read the issue with `gh issue view <n> --comments`. Every comment you write starts with `<!-- autopilot -->`; **any comment without that marker is the owner's answer** (the agent and the owner share one GitHub account, so the author can't tell you). If the owner answered, apply the answer, record it in the story's `## Decisions`, reply on the issue (marker first) and close it, set the story back to `In progress` and continue. If not, skip that story and take the next one that doesn't depend on it; if every remaining story in the epic depends on it, write status `escalated` (same issue) and stop.
   - **An open `bug` issue** (usually filed by the owner from an epic test plan) → fix the oldest one before any new story. This is the same loop without a story file:
     - the issue is the spec;
     - branch `NN-fix-<short-name>`;
     - write a failing test that reproduces it where the bug is testable, then fix it, then §4 verify;
     - PR titled `Fix #<n>: <title>`, with `Fixes #<n>` in the body;
     - then §6 review and §7 CI and merge;
     - write status `merged` with `"story": "bug #<n>"`.
     If the fix would need an owner decision (§1 list), or the report is unclear, comment on the issue with what you need (marker first) and move on to the next item. A `bug` issue whose latest comment carries the marker is waiting for the owner: skip it until a comment without the marker follows.
   - **A `Deferred (OwnerTodo …)` story whose item is now ticked** in `OwnerTodo.md`, in any epic → take it before new stories (oldest epic first), and remove the deferral note.
   - **Otherwise** the argument decides: the given id, or for `next` the first unchecked, non-deferred story in the active epic of `ROADMAP.md`.
4. **Epic boundary.** If the active epic has no unchecked stories left (deferred ones excepted): the epic is ticked in `ROADMAP.md` and its manual test plan `planning/testing/EPIC-PP-EE.md` exists. Both ride along in the last story's PR (§5), so they should already be on `main`. If the plan is missing, write it now as its own docs PR (§5–§7) before doing anything else. The plan covers what shipped and lists the deferred stories under "Not in this epic"; when a deferred story ships later, its PR adds its cases to that epic's plan. Then, without `--cross-epics`, write status `epic-boundary` with the plan's path in `summary`, and stop. With `--cross-epics`, split the next epic into stories (§1 rules apply to each, and the split is recorded in the first story's `## Decisions`), then continue with its first story. If no epics are left in the phase, write `roadmap-done`.
5. Make sure you start from fresh `main`: `git switch main && git pull --ff-only` before creating a branch.

## 1. Author or check the story

If `planning/stories/<id>.md` doesn't exist, write it from the ROADMAP line with the template in `WorkingAgreement.md` §4, pulling the spec through `spec-scout` when more than ~3 docs are involved. Then check it against "Ready when" yourself.

**Stop and escalate at once (§8, no retries) when:**
- the story needs something in the "Escalate" column of `WorkingAgreement.md` §6: a privacy or safety default, monetization posture, security posture, reversing an accepted ADR, moving scope across phases, a feature not in `planning/product/features/`, two authoritative docs in hard conflict, a committed secret;
- the story depends on a **Proposed** ADR (STATE "Pending owner decisions");
- the story needs an **owner action** in an external console (`planning/OwnerTodo.md`), for example Google/Apple sign-in setup or App Check registration, and it isn't ticked there. Spot this now, before writing code. A new owner action you discover goes into `OwnerTodo.md` (right section, why + steps) in the same PR or escalation; never tick an item yourself unless the owner says it's done. If only part of the story needs it, you may ship the part that doesn't, as long as the acceptance criteria still make sense; otherwise escalate. **Exception: account and console work never stops the run** (see below).

**Account and console work is deferred, not escalated** (owner, 2026-11-29). When a story is blocked only by unticked account or console work (`OwnerTodo.md` sections C–F, e.g. Play Console, App Store Connect, the paid Apple account, RevenueCat, AdMob, APNs, a domain, prod setup):
1. Mark it in `ROADMAP.md` as `- [ ] STORY-…: … **Deferred (OwnerTodo <section>: <item>)**`: unchecked, with the reason. Make sure the item is in `OwnerTodo.md` with steps.
2. If part of the story works without the account (shared code, Android-only plumbing, a build that compiles but has no live keys), split that part into its own story and ship it, as long as its acceptance criteria can be proven now. Never ship something unverifiable that touches rules, functions, entitlements or money just to make progress.
3. Move on to the next story; a deferred story doesn't block the epic boundary (§0.4).
4. When the owner ticks the item, the deferred story comes back (§0.3).

An owner **decision** (prices, a policy, a Proposed ADR) is still an escalation; only account and console setup is deferred.

## 2. Decide the open questions yourself

Where you would have asked the owner, answer from the docs in the authority order of `WorkingAgreement.md` §1, using the tie-break at the end of §6 (safer for privacy, consistent with ADRs, simpler, phase-appropriate). Record each answer in a `## Decisions` section of the story file, one line each: the question, the answer, the source. The owner reviews these in the PR after the fact, so make them easy to scan. A question only the owner can answer is an escalation, not a decision.

## 3. Plan, and have it reviewed

1. Write `## Plan` into the story file: files per module, tests, how each acceptance criterion is proven, Android and iOS parity, and how it is verified on Windows (iOS through CI).
2. Run the **`plan-reviewer`** agent on the story file. Fix every `blocker` and `major` finding and record what you changed. Re-run it at most twice (three reviews total). If a blocker is still open after that, it counts as a failed technical attempt chain: escalate (§8).

Do **not** use plan mode: nobody can approve it.

## 4. Branch, implement, verify

- `git switch -c NN-short-name` from fresh `main` (NN = the next PR number; check `gh pr list --state all --limit 1`). Set the story to `In progress`.
- Implement with the matching skills, exactly as `implement-story` steps 6–7 describe.
- `/verify --full` until green. Commit in logical steps as you go, so a crash loses little; push the branch early with `git push -u origin <branch>`.
- Every failure goes through the retry ladder (§8).

## 5. Record and open the PR

1. Tick the story tasks, fill `## Evidence`, set the story to `Done`, tick it in `ROADMAP.md`, and update `planning/STATE.md` as if the PR were merged: "Now" keeps at most 5 items (fold finished epics into one line; never append a line per story), "Next" says what comes next. The guard only lets the merge through on green CI, so "merged" and "Done" are the same event and no follow-up commit is needed. If the PR ends up not merging, you set these back before escalating.
   - Manual checks go in the story's `## Validation`, not in STATE "Next". The owner tests once per epic, not per story.
   - **Last story of the epic** (every other story is done or deferred):
     - also tick the epic in `ROADMAP.md`;
     - write the epic's manual test plan, `planning/testing/EPIC-PP-EE.md`, following `planning/testing/README.md` and gathering every story's Validation and "not verified" items;
     - make STATE "Next" item 1: run that plan;
     - put the plan's path in the status `summary`.
2. Commit, push, then write the PR body to `.autopilot/pr-body.md` and run `gh pr create --draft --base main --head <branch> --title "<story id>: <title>" --body-file .autopilot/pr-body.md`. The body follows `.github/pull_request_template.md`: summary, story link, DoD checklist, "Decisions made by the agent" (copied from the story), "iOS verified by CI" on Windows, and "Not verified".
3. Add the PR link to the story's Evidence and push.

## 6. Second look on the PR

1. Run the **`code-reviewer`** agent on `origin/main...HEAD`. Also run **`security-reviewer`** if the diff touches rules, auth, location, monetization, logging, analytics or `backend/functions`.
2. Write the findings to `.autopilot/review-<pr>.md` (gitignored), starting with the line `<!-- autopilot-review -->`, and post it with `gh pr comment <pr> --body-file .autopilot/review-<pr>.md`.
3. Fix every finding that is a real bug, a rule violation, a parity gap or a missing test. For a finding you reject, say why in a reply comment (marker `<!-- autopilot -->`). Re-run `/verify`, commit, push.
4. Re-review only what changed, at most 2 more rounds. A finding still open after that goes through §8 as a technical problem.

## 7. CI, then merge

1. Wait for CI: `gh pr checks <pr> --watch --interval 60`, with the Bash timeout at its maximum (600000 ms); repeat the command until every check has finished. The iOS jobs can take 10–15 minutes (they finish in seconds when the PR has no iOS-relevant change).
2. **A check failed** → run the **`ci-triage`** agent with the run id (it reads the log on Haiku and returns the first real error and its likely cause; don't load the whole log yourself). Then fix it locally, verify, commit, push, wait again. Open `gh run view <run-id> --log-failed` yourself only when the triage is unclear. Each fix is one attempt on the retry ladder (§8). On Windows the iOS jobs are your only iOS compiler: read its log carefully before changing Swift or `iosMain` code.
3. **`main` moved and the PR conflicts** → `git fetch origin && git merge origin/main`, resolve, verify, push (never rebase a pushed branch, never force-push).
4. **All checks green:**
   - With `--hold-sensitive`, if `gh pr diff <pr> --name-only` touches `backend/firestore.rules`, `backend/storage.rules`, `backend/functions/`, anything with `entitlement`, `unlock`, `purchase` or `location` in its path: run `gh pr ready <pr>`, then escalate with "ready for your review, not merged" (§8) instead of merging.
   - Otherwise: `gh pr ready <pr>`, then read the head with `gh pr view <pr> --json headRefOid --jq .headRefOid` and merge with `gh pr merge <pr> --squash --match-head-commit <sha> --delete-branch`. The guard hook asks GitHub itself and refuses the merge unless the PR is open, not a draft, mergeable, its head is that sha and all required checks passed on it; gh refuses too if the head moved. Never pass `--admin` or `--auto`, never merge any other way.
5. If the guard refuses, its message says why. Checks still running or mergeability not computed yet: wait (`sleep 60`) and retry. Anything else (a red check, conflicts, a moved head): fix it through §8, wait for CI on the new head, and retry with the new sha. Confirm with `gh pr view <pr> --json state,mergeCommit` that the state is `MERGED`.
6. After the merge: `git switch main && git pull --ff-only`, then write status `merged` (§9).

## 8. Retry ladder and escalation

**Technical problems** (a failing test, build or CI job, a reviewer finding, a plan blocker, a merge that won't go through):
- attempt 1 is your first fix; then **at most 2 retries, and each retry must use a different approach** from every earlier attempt (a different root-cause hypothesis, a different design, a different API). Running the same fix again, or a cosmetic variant of it, doesn't count as a retry and isn't allowed;
- before choosing the approach for attempt 2, and again before attempt 3, consult the **advisor** (see "Advisor" above) with the failure and what you already tried;
- log every attempt in the story's `## Evidence` as `attempt N: <approach> → <result>`;
- when the third attempt fails, escalate.

**Owner decisions** (§1's list, plus anything you can't decide from the docs): escalate **immediately**, no retries. Don't try "a different way" around a privacy, safety or monetization question.

**Never** as a way out: weaken or delete a test, skip a check, add a suppression or baseline entry to make detekt/Konsist/lint pass, widen a security rule to make a test pass, or mark something verified that wasn't.

**How to escalate:**
1. Commit and push whatever work exists to the story branch (it may be red; that's fine on a branch).
2. Set the story to `Blocked (<one-line reason>; owner)` and update `STATE.md` (and undo `Done` / the ROADMAP tick if you set them). Commit and push.
3. Make sure the label exists: `gh label create needs-owner --color D93F0B --description "Autopilot is waiting for the owner" --force`. Open an issue with `gh issue create --label needs-owner --assignee @me --title "<story id>: <short question>" --body-file .autopilot/issue.md`. The body starts with `<!-- autopilot -->` and contains: the story and branch/PR, what's blocked, every attempt from the ladder, the options with their trade-offs, **your recommended default**, and exactly what reply unblocks it ("reply with A or B" is ideal).
4. Write status `escalated` with the issue number, and stop.

## 9. Status file (last step, always)

Write `.autopilot/status.json` (the folder is gitignored; create the file with the Write tool):

```json
{ "result": "merged", "story": "STORY-01-02-02", "pr": 12, "issue": null, "summary": "one line for the owner" }
```

`result` is one of: `merged`, `escalated`, `epic-boundary`, `roadmap-done`. The driver treats a missing file as `crashed`, and resumes through §0 on the next run, so it's safe to stop at any point as long as work is committed and pushed.
