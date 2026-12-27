# How the Claude Code setup works here

This folder is for the owner and future contributors. Claude Code does not load this README automatically.

## The layers: what loads when

| Layer | Where | When it enters context | Use it for |
|---|---|---|---|
| Project memory | `/CLAUDE.md` | Every session, in full | The few facts every task needs: what the app is, modules, commands, non-negotiables, where things live. Keep it short; every line costs tokens on every turn |
| Path rules | `.claude/rules/*.md` with `paths:` frontmatter | Only when Claude reads or edits a matching file | Coding rules for one area: Kotlin shared code, Compose UI, strings, backend, shells, planning docs |
| Skills | `.claude/skills/<name>/SKILL.md` (+ templates) | Only the `description` line is always present; the body loads when the task matches or you type `/<name>` | Repeatable procedures: the epic loop, feature scaffolding, Firestore changes, functions, monetization, release, ASO, experiments |
| Subagents | `.claude/agents/*.md` | Run in their **own** context window; only their final report comes back | Isolating heavy reading (`spec-scout`), fresh-eyes review (`code-reviewer`, `security-reviewer`), parallel work (`backend-engineer`), web research (`growth-analyst`) |
| Hooks | `.claude/hooks/*.mjs`, wired in `settings.json` | Run deterministically by the harness, not by the model | Rules that must never depend on memory: block reading or committing real configs, block pushes to main and force-pushes, allow a merge only in one form and only after checking with GitHub that all required checks are green (`merge-check.mjs`); list the ready epics at session start |
| Permissions | `.claude/settings.json` | Always | Pre-approve safe commands (gradle, git read/commit/branch push, draft PRs) and deny dangerous ones |
| Personal overrides | `.claude/settings.local.json`, `CLAUDE.local.md` (gitignored) | Always, for you only | Machine-specific tweaks; never commit them |

**Rule of thumb:**
- A **fact** every task needs goes in `CLAUDE.md`.
- A **rule** for one area goes in `rules/`.
- A **procedure** goes in a skill.
- **Work that would flood the main context or can run in parallel** goes to a subagent.
- **Something that must always happen** goes in a hook.

Subagents are not a "team of roles" handing work to each other. Each one starts cold, so use them where isolation or parallelism pays for that cost.

## Skills

| Skill | Trigger |
|---|---|
| `/project-breakdown` | One-time breakdown from 0.0.1 to launch: launch bar, MVP scope, global rules from `planning/`, foundations and journey epics in `docs/breakdown/` |
| `/epic <id> [frame\|next\|<chunk #>\|close]` | One epic to final: frame the journey, then per chunk brainstorm → HTML mockup → build → draft PR, then close with a device test plan |
| `/verify [--quick\|--full]` | Path- and OS-aware checks (`scripts/verify.sh`) |
| `new-feature` | Screen + ViewModel + repository + fake + firebaseData impl + DI + route + tests from `templates/` |
| `platform-capability` | Native capability behind a shared contract on both platforms |
| `firestore-change` | Schema or rules change with emulator tests |
| `cloud-function` | v2 function with idempotency, redaction, tests |
| `monetization` | RevenueCat / AdMob server-side verification / entitlements without client trust |
| `analytics-event` | Typed, PII-free analytics |
| `adr` | Proposed decision record + index + OVERVIEW open questions |
| `upgrade-deps` | Safe dependency bumps |
| `/release` | Store submission checklist (4.3 / 1.2 / privacy / rollout) |
| `store-listing` | ASO copy and screenshot plan |
| `growth-experiment` | Remote Config / RevenueCat experiments |
| `avatar-art` | Draw, fit, check and save avatar images in the comic style |

## Everyday usage

- **Start a session:** the hook prints the branch and the epics that are ready to start or in progress. Run `/epic <id>`.
- **Context hygiene:**
  - `/clear` between chunks (the epic's `progress.md` lets the next session resume);
  - plan mode (Shift+Tab) for anything non-trivial;
  - `/compact` in long sessions;
  - ask for `spec-scout` instead of "read the planning docs".
- **Parallel work:** one interactive session plus at most one background session that needs no input (e.g. a backend-only epic), in its own worktree, never touching the same files.
- **Models:** the main session uses your default; `spec-scout` runs on Haiku (cheap reading); the reviewers and `backend-engineer` run on Sonnet.
- **iOS on Windows:** not buildable locally. The draft PR's macOS CI job (reported as `iOS shared tests` and `iOS app build`) is the check, and the session hook reminds the agent of that. If GitHub had no free Mac, the check fails without a code problem and `.github/workflows/retry-ios.yml` re-runs it (4 attempts at most); re-run it by hand only after that.

## MCP servers (optional, per machine)

The Firebase MCP server lets Claude query projects, rules and emulators. It is configured per machine because `npx` needs a wrapper on native Windows:

- **macOS:** `claude mcp add firebase -s local -- npx -y firebase-tools@15 mcp --dir backend`
- **Windows:** `claude mcp add firebase -s local -- cmd /c npx -y firebase-tools@15 mcp --dir backend`

It uses your `firebase login`. Keep deploys in CI. The Figma MCP is already enabled as a plugin at user level.

## Maintaining this setup
- Keep `CLAUDE.md` under about 150 lines. If a rule applies to one area only, move it to `rules/`.
- When a pattern changes (for example the real `StateViewModel` lands), update the skill templates in the same PR.
- Test the hooks after editing: run `node .claude/hooks/guard.mjs` with a sample JSON on stdin (exit 2 means blocked).
