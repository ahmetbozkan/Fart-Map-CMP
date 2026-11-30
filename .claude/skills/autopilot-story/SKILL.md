---
name: autopilot-story
description: Router for the unattended story loop. The autopilot now runs each story in three fresh sessions with a model chosen per phase - /autopilot-plan (strongest model), /autopilot-build (the model the plan picked), /autopilot-ship (mid-tier with an advisor). scripts/autopilot.sh drives them; use only when the owner types /autopilot-story.
disable-model-invocation: true
argument-hint: "[next | STORY-PP-EE-SS] [--cross-epics] [--hold-sensitive]"
---

# Autopilot: one story, start to merge (router)

`scripts/autopilot.sh` normally runs a story as three separate headless sessions, so each starts small and runs on the right model:

| Phase | Skill | Model (driver default) | Ends with status |
|---|---|---|---|
| plan | `/autopilot-plan` | Opus, effort high | `planned` (or `pr-open`, `escalated`, `epic-boundary`, `roadmap-done`) |
| build | `/autopilot-build` | the plan's `Executor:` (Sonnet by default, Opus for risky stories, Haiku for docs-only), effort medium, Opus advisor | `pr-open` or `escalated` |
| ship | `/autopilot-ship` | Sonnet, effort medium, Opus advisor | `merged` or `escalated` |

Shared rules (commands, interruptions, retry ladder, advisor, escalation, status file) are in `RULES.md` next to this file.

**If you were started directly with `/autopilot-story`** (one session for everything, e.g. a manual run): read `RULES.md`, then follow `.claude/skills/autopilot-plan/SKILL.md`, `.claude/skills/autopilot-build/SKILL.md` and `.claude/skills/autopilot-ship/SKILL.md` in order, skipping each phase's "write status and stop" except the last one, and write the final status (`merged`, `escalated`, `epic-boundary` or `roadmap-done`) at the end.
