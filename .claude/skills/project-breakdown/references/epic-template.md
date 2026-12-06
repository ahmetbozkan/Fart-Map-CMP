# Epic file template

Path: `docs/breakdown/epics/NN-<id>/epic.md`, with `NN-<id>` from the build script output. Keep it short: it seeds the epic's `frame` session (the `epic` skill), which adds the flow map, refines the chunks and keeps the status table current.

```markdown
# <Title>

| | |
|---|---|
| ID | `<id>` |
| Kind | Journey / Foundation / Assets / Owner |
| Size | S / M / L (for L: why it can't be split) |
| Wave | <n> |
| Depends on | `<id>` (<what this epic uses from it>), … or "none" |
| Unlocks | `<id>`, … or "none" |
| Launch bar | The launch-bar items this epic serves |
| Status | Not started / Framing / Building / Owner test / Done |

## Goal
One or two sentences: what a user (or the team) can do when this epic is done.

## Journey
Journey epics: the steps in order, one line each ("opens the map → taps the FAB → …"). Other kinds: "n/a".

## Screens
Journey epics: each screen or sheet this epic builds, with one line on its job. Mark screens that only get extended because an earlier journey built them. Other kinds: the deliverables.

## Chunks (rough, refined in `frame`)
| # | Chunk | Kind | Status |
|---|---|---|---|
| 1 | Framing | frame | Not started |
| 2 | <Backend: …> | backend | Not started |
| 3 | <Screen: …> | screen | Not started |
| n | Journey close | close | Not started |

## Builds on
- Existing code and earlier epics it uses (modules, collections, functions, components).

## Out of scope
- Related work owned by another epic (name its id) or moved post-launch.

## Rules that apply
- The `RULES.md` entries that matter most here (ids or one-liners), so the epic session doesn't reread everything.

## Decisions from the breakdown
- Scope and architecture decisions from the interview that apply here, with the reason.

## Open questions for the epic session
- Behavior, design, data and edge-case questions parked during the breakdown.
```
