---
name: autopilot-ship
description: Autopilot phase 3 of 3 (ship). Takes an open draft PR through code and security review, fixes, CI and the hook-checked squash merge. Run by scripts/autopilot.sh on a mid-tier model with an advisor; use only when the owner types /autopilot-ship.
disable-model-invocation: true
argument-hint: "<item> <branch> <pr> [--hold-sensitive]"
---

# Autopilot phase 3: ship

First read `.claude/skills/autopilot-story/RULES.md` (R1–R6). This session ends when the PR is merged, or when you must escalate.

Arguments: the work item, its branch and PR number; `--hold-sensitive` (see §2.4).

## 0. Orient
`git switch <branch>` and `git pull --ff-only`. Read the story's acceptance criteria and `## Decisions` (not the whole plan), and `gh pr view <pr>`. You don't need the implementation history; the diff is the source of truth.

## 1. Second look on the PR
1. If the PR has no `<!-- autopilot-review -->` comment yet: run the **`code-reviewer`** agent on `origin/main...HEAD`. Also run **`security-reviewer`** if the diff touches rules, auth, location, monetization, logging, analytics or `backend/functions`.
2. Write the findings to `.autopilot/review-<pr>.md`, starting with `<!-- autopilot-review -->`, and post it with `gh pr comment <pr> --body-file .autopilot/review-<pr>.md`.
3. Fix every finding that is a real bug, a rule violation, a parity gap or a missing test. For a finding you reject, say why in a reply comment (marker `<!-- autopilot -->`). Re-run `/verify`, commit, push.
4. Re-review only what changed, at most 2 more rounds. A finding still open after that goes through R3.

## 2. CI, then merge
1. Wait for CI: `gh pr checks <pr> --watch --interval 60`, with the Bash timeout at its maximum (600000 ms); repeat until every check has finished. The iOS jobs take 10–15 minutes (seconds when the PR has no iOS-relevant change).
2. **A check failed** → run the **`ci-triage`** agent with the run id; don't load the whole log yourself (open `gh run view <run-id> --log-failed` only when the triage is unclear). Fix locally, verify, commit, push, wait again. Each fix is one attempt on the retry ladder (R3). On Windows the iOS jobs are your only iOS compiler: read their triage carefully before changing Swift or `iosMain` code.
3. **`main` moved and the PR conflicts** → `git fetch origin && git merge origin/main`, resolve, verify, push (never rebase a pushed branch, never force-push).
4. **All checks green:**
   - With `--hold-sensitive`, if `gh pr diff <pr> --name-only` touches `backend/firestore.rules`, `backend/storage.rules`, `backend/functions/`, or anything with `entitlement`, `unlock`, `purchase` or `location` in its path: `gh pr ready <pr>`, then escalate with "ready for your review, not merged" (R5) instead of merging.
   - Otherwise: `gh pr ready <pr>`, read the head with `gh pr view <pr> --json headRefOid --jq .headRefOid`, and merge with `gh pr merge <pr> --squash --match-head-commit <sha> --delete-branch`. The guard hook checks with GitHub and refuses the merge unless the PR is open, not a draft, mergeable, its head is that sha and all required checks passed on it. Never pass `--admin` or `--auto`, never merge any other way.
5. If the guard refuses, its message says why. Checks still running or mergeability not computed: `sleep 60` and retry. Anything else (a red check, conflicts, a moved head): fix it through R3, wait for CI on the new head, retry with the new sha. Confirm with `gh pr view <pr> --json state,mergeCommit` that the state is `MERGED`.
6. If the PR can't be merged and you escalate, set the story's `Done`, the ROADMAP tick and STATE back first (R5).
7. After the merge: `git switch main && git pull --ff-only`, then write status `merged` with `story` and `pr` (R6), and stop.
