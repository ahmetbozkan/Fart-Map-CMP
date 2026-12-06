# Screen file template

Path: `docs/breakdown/epics/NN-<id>/screens/<screen>.md`. Written after the brainstorm is confirmed; it's the build session's spec, together with the approved mockup. Decisions, not prose: one line each.

```markdown
# <Screen name>

| | |
|---|---|
| Epic / chunk | `<epic-id>` / <#> |
| Size | S / M / L |
| Mockup | `mockups/<screen>.html` (approved <date> / not yet) |
| Status | Brainstorm / Mockup / Building / PR #<n> / Done |

## Purpose
One sentence. Entry points → this screen → where the user goes next.

## Decisions
- <decision> (why, if not obvious)

## States
| State | What the user sees |
|---|---|
| Loading | … |
| Empty | … |
| Error / offline | … |
| <normal states> | … |

## Data and backend
- What it reads and writes; which repository, collection or function; what the server enforces.

## Monetization and safety
- Locked items, unlock paths, what stays free; report/block; age-band and visibility rules.

## Analytics
- Events and their parameters (no PII, no coordinates).

## Existing code
- Kept: <ViewModel / repository / domain logic that stays>. Rebuilt: <what's replaced>.

## Out of scope
- …

## Build notes
- Differences from the mockup Compose forces; open points the build may decide alone.
```
