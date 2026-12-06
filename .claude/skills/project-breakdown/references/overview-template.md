# OVERVIEW.md template

`docs/breakdown/OVERVIEW.md` is the map of the whole path to launch. Fill every section; write "none" rather than dropping one.

```markdown
# Fart Map: Breakdown to launch

> Created with project-breakdown on <date>. Starting context for the epic sessions, not a living spec: each epic's folder holds its real decisions and mockups.

## Vision
2–4 sentences: what the product is, who it's for, what makes it spread.

## Launch bar
The checklist "launch ready" means. Each line names the epics that serve it.
- [ ] <bar item> (`epic-id`, …)

## Scope
**In the MVP:** features, grouped by journey or foundation.
**Post-launch:** excluded features, one line each on why.

## Existing foundations
What the 0.0.1 codebase gives us and is kept (backend, rules, functions, auth, architecture, CI). Existing UI is rebuilt fresh on the new design system.

## Global rules
See `RULES.md` (kept from `planning/` in phase 2). Only the headline rules here.

## Journeys and screens
| Journey epic | Screens it builds | Screens it extends |
|---|---|---|

## Waves
| Wave | Epics (parallelizable) |
|---|---|
| 1 | `id` (Kind, size), … |

**Critical path:** `a` → `b` → `c`.
**Gated by the owner:** owner and assets epics other epics wait on.

## Epic index
| # | Epic | Kind | Size | Wave | Depends on | Unlocks | Status |
|---|---|---|---|---|---|---|---|
| 01 | [Title](epics/01-id/epic.md) | Foundation | M | 1 | — | `x`, `y` | Not started |

## Global open questions
Questions that affect several epics; the first epic session to reach one settles it and records it here.

## Viewing the graph
Open `graph.html` in a browser. After editing `graph.json`, regenerate:
`python3 .claude/skills/project-breakdown/scripts/build_graph.py docs/breakdown/graph.json`

## Starting an epic
Run the `epic` skill with the epic id: `/epic <id>` (it starts in `frame` mode for a new epic, then continues with the next open chunk).
```
