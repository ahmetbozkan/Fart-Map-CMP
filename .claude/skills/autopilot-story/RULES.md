# Autopilot shared rules

Read once at the start of every phase session (`autopilot-plan`, `autopilot-build`, `autopilot-ship`). Section numbers (§0–§7) refer to the phase skills; §R1–§R6 are here.

You run headless (`claude -p`), launched by `scripts/autopilot.sh`. **Nobody is watching and nobody can answer a prompt.** A tool call that isn't allowed is denied, not asked. Everything in `CLAUDE.md` and `planning/WorkingAgreement.md` holds, except that the owner's approvals are replaced by the checks in the phase skills. Hooks still block secrets, pushes to `main`, force-pushes and any merge other than the hook-checked form in `autopilot-ship`.

## R1. Commands that pass headless permissions
Allowed commands come from `.claude/settings.json` plus `.claude/autopilot.settings.json`. A denied command fails without asking anyone and wastes turns, so:
- run every command from the repository root, which is already the working directory: no `cd <path> &&` prefixes, no `VAR=value cmd` prefixes (`scripts/verify.sh` finds Java itself);
- backend commands: `npm --prefix backend/functions run <script>`;
- keep each Bash call to one command where you can; pipes into `tail`, `grep` or `head` are fine;
- multi-line text (PR bodies, review comments, issues) goes in a file under `.autopilot/` (create it with Write), then `--body-file`; never inline it with `--body "..."`;
- push with `git push -u origin <branch>`;
- read files with Read (use offset/limit on long files) rather than `cat`; re-read a file only when it changed;
- if a command you need is denied, don't keep trying variants: use an allowed equivalent, or count it as an attempt on the retry ladder (R3) and name the command in the escalation so the owner can allow it.

## R2. Interruptions
The driver may stop you at any time (usage limit, crash, the owner) and later resumes the same session or starts a fresh session of the same phase. Commit and push after each meaningful step, so at most a few minutes of work is only on disk. When resumed, check `git status`, the branch and the story before doing anything else.

## R3. Retry ladder
**Technical problems** (a failing test, build or CI job, a reviewer finding, a plan blocker, a merge that won't go through):
- attempt 1 is your first fix; then **at most 2 retries, each with a different approach** from every earlier attempt (a different root-cause hypothesis, design or API). The same fix again, or a cosmetic variant, isn't allowed;
- before choosing the approach for attempt 2, and again before attempt 3, consult the **advisor** (R4) with the failure and what you already tried;
- log every attempt in the story's `## Evidence` as `attempt N: <approach> → <result>`;
- when the third attempt fails, escalate (R5).

**Owner decisions** (the `autopilot-plan` §1 list, plus anything you can't decide from the docs): escalate **immediately**, no retries.

**Never** as a way out: weaken or delete a test, skip a check, add a suppression or baseline entry to make detekt/Konsist/lint pass, widen a security rule to make a test pass, or mark something verified that wasn't.

## R4. Advisor
In the build and ship phases the driver usually runs you on a mid-tier model with a stronger advisor attached (`--advisor`). A consult sends your whole conversation to the stronger model, uncached, so it costs real money. Consult only:
- before retry attempts 2 and 3 (R3);
- when stuck on a design question the story's `## Plan` doesn't settle and that is expensive to undo.

The plan phase already ran on the strongest model, so don't re-litigate the plan. If advice conflicts with what you can verify (a test result, a spec line), follow the evidence and note the conflict in `## Evidence`. If no advisor is attached, skip these steps.

## R5. How to escalate
1. Commit and push whatever work exists to the story branch (it may be red; that's fine on a branch).
2. Set the story to `Blocked (<one-line reason>; owner)` and update `STATE.md` (undo `Done` / the ROADMAP tick if you set them). Commit and push.
3. `gh label create needs-owner --color D93F0B --description "Autopilot is waiting for the owner" --force`, then `gh issue create --label needs-owner --assignee @me --title "<story id>: <short question>" --body-file .autopilot/issue.md`. The body starts with `<!-- autopilot -->` and contains: the story and branch/PR, what's blocked, every attempt from the ladder, the options with their trade-offs, **your recommended default**, and exactly what reply unblocks it ("reply with A or B" is ideal).
4. Write status `escalated` with the issue number (R6), and stop.

Every comment you write on GitHub starts with `<!-- autopilot -->`; any comment without that marker is the owner's (the agent and the owner share one account).

## R6. Status file (last step of every phase, always)
Write `.autopilot/status.json` (gitignored; create it with Write):

```json
{ "result": "planned", "story": "STORY-01-02-02", "branch": "12-public-profile", "executor": "sonnet", "risk": "normal", "pr": null, "issue": null, "summary": "one line for the owner" }
```

| Phase | `result` values |
|---|---|
| plan | `planned` (with `branch`, `executor`, `risk`), `escalated`, `epic-boundary`, `roadmap-done` |
| build | `pr-open` (with `pr`), `escalated` |
| ship | `merged` (with `pr`), `escalated` |

The driver treats a missing file as a crash and resumes the same phase, so it's safe to stop at any point as long as work is committed and pushed.
